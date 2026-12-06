// PLATFORM SEAM. Registers the device for APNs push on iOS and tells the backend its token.
// No-op on the web (Capacitor's push plugin has no browser implementation). All failures are
// swallowed: push is a best-effort enhancement and must never break sign-in.
import { Capacitor } from '@capacitor/core';
import { PushNotifications } from '@capacitor/push-notifications';
import { API_BASE_URL } from '../core/config.js';
import { authFetch } from '../core/http.js';

let registeredToken = null;
let listenersAdded = false;

function isNative() {
  return Capacitor.isNativePlatform();
}

async function postToken(token) {
  try {
    await authFetch(`${API_BASE_URL}/notifications/device-token`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      credentials: 'include',
      body: JSON.stringify({ token, platform: 'ios' }),
    });
    registeredToken = token;
  } catch (error) {
    console.warn('Push token registration failed:', error?.message);
  }
}

/**
 * Requests notification permission (once) and registers for APNs, forwarding the device token to
 * the backend. Call after a user is signed in. A denied permission is not an error.
 */
export async function registerPushNotifications() {
  if (!isNative()) return;
  try {
    let permission = await PushNotifications.checkPermissions();
    if (permission.receive === 'prompt' || permission.receive === 'prompt-with-rationale') {
      permission = await PushNotifications.requestPermissions();
    }
    if (permission.receive !== 'granted') return; // user declined — nothing more to do

    if (!listenersAdded) {
      await PushNotifications.addListener('registration', (token) => { postToken(token.value); });
      await PushNotifications.addListener('registrationError', (err) =>
        console.warn('Push registration error:', err?.error));
      listenersAdded = true;
    }
    await PushNotifications.register();
  } catch (error) {
    console.warn('Push setup failed:', error?.message);
  }
}

/**
 * Removes this device's token from the backend and tears down listeners. Call on logout BEFORE the
 * session token is cleared, so the authenticated DELETE succeeds.
 */
export async function unregisterPushNotifications() {
  if (!isNative()) return;
  try {
    if (registeredToken) {
      await authFetch(`${API_BASE_URL}/notifications/device-token`, {
        method: 'DELETE',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ token: registeredToken }),
      });
    }
    await PushNotifications.removeAllListeners();
  } catch (error) {
    console.warn('Push unregister failed:', error?.message);
  } finally {
    listenersAdded = false;
    registeredToken = null;
  }
}
