import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { AxiosError, AxiosHeaders } from 'axios';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { apiClient, samlLogout, setAccessToken } from './api/client';

vi.mock('./auth/msal', () => ({
  apiScope: 'api://test/registration.read',
  writeScope: 'api://test/registration.write',
  adminScope: 'api://test/registration.admin',
  acquireApiToken: vi.fn(async () => 'memory-token'),
}));

vi.mock('./auth/localPkce', () => ({
  beginLocalLogin: vi.fn(async () => undefined),
  finishLocalLogin: vi.fn(async () => null),
}));

vi.mock('./api/client', async () => {
  const actual = await vi.importActual<typeof import('./api/client')>('./api/client');
  return {
    ...actual,
    samlLogout: vi.fn(async () => ({ headers: {}, data: {} })),
  };
});

describe('App', () => {
  beforeEach(() => {
    setAccessToken(null);
    localStorage.clear();
    vi.restoreAllMocks();
  });

  it('shows protocol cards and hides the avatar when signed out', async () => {
    vi.spyOn(apiClient, 'get').mockImplementation(async (url) => {
      if (url === '/public/protocols') {
        return { data: [
          { protocol: 'SAML 2.0', role: 'SSO', whyNeeded: 'SSO' },
          { protocol: 'OAuth 2.0', role: 'API', whyNeeded: 'API' },
        ] };
      }
      throw { response: { status: 401 } };
    });
    render(<App />);
    expect(await screen.findByText('1. SAML 2.0')).toBeInTheDocument();
    expect(screen.getByText('2. OAuth 2.0')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Sign in with Entra ID/ })).toBeInTheDocument();
    expect(screen.queryByLabelText('Signed-in portrait')).not.toBeInTheDocument();
  });

  it('shows the human-figure avatar after /api/auth/me succeeds', async () => {
    vi.spyOn(apiClient, 'get').mockImplementation(async (url) => {
      if (url === '/public/protocols') {
        return { data: [] };
      }
      if (url === '/auth/me') {
        return { data: { name: 'admin@examplecorp.com', idp: 'azure', authorities: ['ROLE_USER'], protocol: 'SAML 2.0' } };
      }
      throw new Error(`unexpected ${url}`);
    });
    render(<App />);
    expect(await screen.findByLabelText('Signed-in portrait')).toBeInTheDocument();
    expect(screen.getAllByText('admin@examplecorp.com').length).toBeGreaterThan(0);
  });

  it('reports 401 when registrations are called without a token', async () => {
    vi.spyOn(apiClient, 'get').mockImplementation(async (url) => {
      if (url === '/public/protocols') {
        return { data: [] };
      }
      if (url === '/auth/me') {
        throw { response: { status: 401 } };
      }
      throw { response: { status: 401 } };
    });
    render(<App />);
    await userEvent.click(await screen.findByRole('button', { name: /without Bearer Token/ }));
    expect(await screen.findByText(/401 Unauthorized/)).toBeInTheDocument();
  });

  it('calls registrations with a mocked token and keeps the token out of localStorage', async () => {
    vi.spyOn(apiClient, 'get').mockImplementation(async (url) => {
      if (url === '/public/protocols') {
        return { data: [] };
      }
      if (url === '/auth/me') {
        return { data: { name: 'admin@examplecorp.com', idp: 'azure', authorities: ['ROLE_USER'], protocol: 'SAML 2.0' } };
      }
      if (url === '/registrations') {
        return { data: { protocol: 'OAuth 2.0', scopes: 'registration.read', items: [] } };
      }
      throw new Error(`unexpected ${url}`);
    });
    render(<App />);
    await userEvent.click(await screen.findByRole('button', { name: /Get token and call/ }));
    expect(await screen.findByText(/200 OK/)).toBeInTheDocument();
    expect(localStorage.getItem('accessToken')).toBeNull();
    expect(localStorage.length).toBe(0);
  });

  it('signs out through POST /logout', async () => {
    vi.spyOn(apiClient, 'get').mockImplementation(async (url) => {
      if (url === '/public/protocols') {
        return { data: [] };
      }
      if (url === '/auth/me') {
        return { data: { name: 'admin@examplecorp.com', idp: 'azure', authorities: ['ROLE_USER'], protocol: 'SAML 2.0' } };
      }
      throw new Error(`unexpected ${url}`);
    });
    render(<App />);
    await userEvent.click(await screen.findByRole('button', { name: /Single Logout/ }));
    await waitFor(() => expect(samlLogout).toHaveBeenCalled());
    expect(await screen.findByRole('button', { name: /Sign in with Entra ID/ })).toBeInTheDocument();
  });

  it('shows problem detail on 403', async () => {
    vi.spyOn(apiClient, 'get').mockImplementation(async (url) => {
      if (url === '/public/protocols') {
        return { data: [] };
      }
      if (url === '/auth/me') {
        return { data: { name: 'admin@examplecorp.com', idp: 'azure', authorities: ['ROLE_USER'], protocol: 'SAML 2.0' } };
      }
      const error = new AxiosError('Forbidden');
      error.response = {
        status: 403,
        statusText: 'Forbidden',
        data: { detail: 'Insufficient scope' },
        headers: {},
        config: { headers: new AxiosHeaders() },
      };
      throw error;
    });
    render(<App />);
    await userEvent.click(await screen.findByRole('button', { name: /Get token and call/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Insufficient scope');
  });
});
