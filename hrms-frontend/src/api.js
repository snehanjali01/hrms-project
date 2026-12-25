import axios from "axios";
import { clearAuth, getToken } from "./auth";

// A starting server accepts the connection and then holds it open without answering. Without a
// timeout the browser waits indefinitely, the response interceptor below never runs, and the
// screen sits on "Loading..." saying nothing. Giving up after 15s turns that silence into an
// error the interceptor can retry and report.
const REQUEST_TIMEOUT_MS = 15000;

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || "http://localhost:8080/api",
  timeout: REQUEST_TIMEOUT_MS,
});

// The demo runs on a free server that is shut down after 15 minutes without traffic, so the
// first request after a quiet spell has to wait for it to start. Retrying here rather than in
// each screen means every page survives a cold start, not only the login form.
const WAKE_UP_RETRIES = 9;
const WAKE_UP_RETRY_MS = 20000;
export const WAKE_UP_EVENT = "hrms:waking-up";

const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

// A server that is still starting answers 502/503 through the proxy, times out our own clock
// while it boots, or does not answer at all. A 4xx is a real answer and must be shown to the
// user instead of being retried.
function looksLikeTheServerIsStarting(error) {
  return !error.response || error.response.status >= 500;
}

function announceWakingUp(waking) {
  window.dispatchEvent(new CustomEvent(WAKE_UP_EVENT, { detail: { waking } }));
}

api.interceptors.request.use((config) => {
  const token = getToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => {
    announceWakingUp(false);
    return response;
  },
  async (error) => {
    // An expired or invalid token comes back as 401: drop the login and return to the login screen.
    if (error.response?.status === 401 && getToken()) {
      clearAuth();
      window.location.reload();
      return Promise.reject(error);
    }

    const request = error.config;
    if (!request || !looksLikeTheServerIsStarting(error)) {
      announceWakingUp(false);
      return Promise.reject(error);
    }

    request.wakeUpAttempt = (request.wakeUpAttempt ?? 0) + 1;
    if (request.wakeUpAttempt > WAKE_UP_RETRIES) {
      announceWakingUp(false);
      return Promise.reject(error);
    }

    announceWakingUp(true);
    await wait(WAKE_UP_RETRY_MS);
    return api(request);
  }
);

export default api;
