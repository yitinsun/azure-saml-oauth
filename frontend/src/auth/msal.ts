import { PublicClientApplication } from '@azure/msal-browser';

const tenantId = import.meta.env.VITE_AZURE_TENANT_ID ?? '';
const spaClientId = import.meta.env.VITE_AZURE_SPA_CLIENT_ID ?? '';
const apiClientId = import.meta.env.VITE_AZURE_API_CLIENT_ID ?? '';

export const apiScope = `api://${apiClientId}/registration.read`;
export const writeScope = `api://${apiClientId}/registration.write`;
export const adminScope = `api://${apiClientId}/registration.admin`;

export const msal = new PublicClientApplication({
  auth: {
    clientId: spaClientId,
    authority: `https://login.microsoftonline.com/${tenantId}`,
    redirectUri: 'http://localhost:5173',
  },
  cache: {
    cacheLocation: 'memoryStorage',
  },
});

export async function acquireApiToken(scopes: string[] = [apiScope]): Promise<string> {
  await msal.initialize();
  const account = msal.getAllAccounts()[0];
  try {
    const silent = await msal.acquireTokenSilent({
      account,
      scopes,
    });
    return silent.accessToken;
  } catch {
    const interactive = await msal.acquireTokenPopup({
      scopes,
    });
    return interactive.accessToken;
  }
}
