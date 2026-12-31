const asBase = 'http://localhost:8082';
const clientId = 'control-center-registration-ui';
const redirectUri = 'http://localhost:5173';

function randomUrlSafe(bytes = 32): string {
  const buffer = new Uint8Array(bytes);
  crypto.getRandomValues(buffer);
  return btoa(String.fromCharCode(...buffer)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

async function sha256(value: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(value));
  return btoa(String.fromCharCode(...new Uint8Array(digest)))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
}

export async function beginLocalLogin(scopes = 'openid registration.read'): Promise<void> {
  const verifier = randomUrlSafe();
  const state = randomUrlSafe(16);
  sessionStorage.setItem('pkce_verifier', verifier);
  sessionStorage.setItem('oauth_state', state);
  const challenge = await sha256(verifier);
  const url = new URL(`${asBase}/oauth2/authorize`);
  url.searchParams.set('response_type', 'code');
  url.searchParams.set('client_id', clientId);
  url.searchParams.set('redirect_uri', redirectUri);
  url.searchParams.set('scope', scopes);
  url.searchParams.set('state', state);
  url.searchParams.set('code_challenge', challenge);
  url.searchParams.set('code_challenge_method', 'S256');
  window.location.assign(url.toString());
}

let finishInFlight: Promise<string | null> | null = null;

export async function finishLocalLogin(): Promise<string | null> {
  if (finishInFlight) {
    return finishInFlight;
  }
  finishInFlight = completeLocalLogin();
  try {
    return await finishInFlight;
  } finally {
    finishInFlight = null;
  }
}

async function completeLocalLogin(): Promise<string | null> {
  const params = new URLSearchParams(window.location.search);
  const code = params.get('code');
  const state = params.get('state');
  if (!code) {
    return null;
  }
  if (state !== sessionStorage.getItem('oauth_state')) {
    throw new Error('OAuth state mismatch');
  }
  const verifier = sessionStorage.getItem('pkce_verifier');
  sessionStorage.removeItem('pkce_verifier');
  sessionStorage.removeItem('oauth_state');
  const body = new URLSearchParams({
    grant_type: 'authorization_code',
    code,
    redirect_uri: redirectUri,
    client_id: clientId,
    code_verifier: verifier ?? '',
  });
  const response = await fetch(`${asBase}/oauth2/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body,
  });
  if (!response.ok) {
    throw new Error('Token endpoint rejected the authorization code');
  }
  const payload = await response.json() as { access_token: string };
  window.history.replaceState({}, '', '/');
  return payload.access_token;
}
