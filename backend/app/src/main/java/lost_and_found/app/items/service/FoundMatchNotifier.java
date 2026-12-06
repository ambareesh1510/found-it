package lost_and_found.app.items.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.locationtech.jts.geom.Point;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lost_and_found.app.items.domain.ItemPost;
import lost_and_found.app.items.infra.ItemPostRepository;
import lost_and_found.app.shared.domain.User;
import lost_and_found.app.shared.domain.UserSettings;
import lost_and_found.app.shared.infra.UserSettingsRepository;
import lost_and_found.app.shared.service.EmailService;
import lost_and_found.app.shared.service.PushService;

/**
 * Notifies the owners of open LOST reports that a newly posted FOUND item may match (the Settings
 * "Found Item Matches" alert), over two channels: email (gated on {@code email_updates}) and push
 * (gated on {@code push_notifications}). Runs asynchronously so posting a found item never blocks on
 * or fails because of a notification. Neither channel carries any found-item detail — the nudge
 * references only the recipient's own lost report (see {@link EmailService} and docs/security.md).
 */
@Service
public class FoundMatchNotifier {

    private static final Logger log = LoggerFactory.getLogger(FoundMatchNotifier.class);

    /** 1 mile, the lost-search default radius. */
    static final double MATCH_RADIUS_METERS = 1609.34;

    private final ItemPostRepository itemPostRepository;
    private final UserSettingsRepository settingsRepository;
    private final EmailService emailService;
    private final PushService pushService;

    public FoundMatchNotifier(
        ItemPostRepository itemPostRepository,
        UserSettingsRepository settingsRepository,
        EmailService emailService,
        PushService pushService
    ) {
        this.itemPostRepository = itemPostRepository;
        this.settingsRepository = settingsRepository;
        this.emailService = emailService;
        this.pushService = pushService;
    }

    /**
     * Emails each eligible owner of an open LOST report matching a just-posted FOUND item. Takes the
     * found item's fields directly (not its id) so it does not race the still-committing create
     * transaction. One email per owner; a single failed send does not stop the others.
     *
     * @param category the found item's category
     * @param location the found item's point
     * @param finderUserId the poster, excluded from matches
     */
    @Async
    @Transactional(readOnly = true)
    public void notifyForFoundItem(String category, Point location, Long finderUserId) {
        if (category == null || location == null || finderUserId == null) return;

        List<ItemPost> matches = itemPostRepository.findMatchingLostReports(
            category, location, MATCH_RADIUS_METERS, finderUserId);
        log.debug("found-match check: category={}, finder={}, {} candidate report(s)",
            category, finderUserId, matches.size());

        Set<Long> processed = new HashSet<>();
        for (ItemPost lostReport : matches) {
            User owner = lostReport.getUser();
            if (owner == null || owner.getId() == null) continue;
            if (owner.getId().equals(finderUserId)) continue;   // defensive; SQL already excludes
            if (!processed.add(owner.getId())) continue;        // one notification per owner

            UserSettings settings = settingsRepository.findById(owner.getId()).orElse(null);
            if (settings == null || !settings.isFoundItemMatches()) continue;  // event toggle off / no row

            // Email channel: gated on Email Updates.
            if (settings.isEmailUpdates()) {
                try {
                    emailService.sendFoundMatchEmail(owner.getEmail(), lostReport.getTitle());
                } catch (Exception e) {
                    // Best-effort: log and keep notifying the rest.
                    log.warn("Found-match email to user {} failed: {}", owner.getId(), e.getMessage());
                }
            }

            // Push channel: gated on the master Push Notifications toggle. No found-item detail.
            if (settings.isPushNotifications()) {
                pushService.sendToUser(owner.getId(), PUSH_TITLE, pushBody(lostReport.getTitle()),
                    Map.of("type", "found_match"));
            }
        }
    }

    private static final String PUSH_TITLE = "A found item may match your lost report";

    /** Push body: references only the recipient's own report title, never the found item. */
    private static String pushBody(String lostReportTitle) {
        String ref = (lostReportTitle == null || lostReportTitle.isBlank())
            ? "one of your lost reports"
            : "“" + lostReportTitle + "”";
        return "Open the app and run your search for " + ref + " to check for a match.";
    }
}
