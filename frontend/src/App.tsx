import { useEffect, useState, type FormEvent } from 'react';
import { apiClient, problemDetail, samlLogout, setAccessToken } from './api/client';
import { acquireApiToken, adminScope, apiScope, writeScope } from './auth/msal';
import { beginLocalLogin, finishLocalLogin } from './auth/localPkce';
import { HumanAvatar } from './components/HumanAvatar';
import { ProtocolCompareCard } from './components/ProtocolCompareCard';

interface UserInfo {
  name: string;
  idp: string;
  authorities: string[];
  protocol: string;
}

interface ProtocolNote {
  protocol: string;
  role: string;
  whyNeeded: string;
}

interface RegistrationRecord {
  id: string;
  serviceName: string;
  owner: string;
  status: string;
  createdAt: string;
}

const localMode = import.meta.env.VITE_AUTH_MODE === 'local';

export function App() {
  const [user, setUser] = useState<UserInfo | null>(null);
  const [protocols, setProtocols] = useState<ProtocolNote[]>([]);
  const [apiResult, setApiResult] = useState('');
  const [problem, setProblem] = useState('');
  const [items, setItems] = useState<RegistrationRecord[]>([]);
  const [serviceName, setServiceName] = useState('');
  const [busy, setBusy] = useState(false);
  const [adminReady, setAdminReady] = useState(false);

  useEffect(() => {
    apiClient.get<ProtocolNote[]>('/public/protocols')
      .then((res) => setProtocols(res.data))
      .catch(() => setProtocols([]));
    apiClient.get<UserInfo>('/auth/me')
      .then((res) => setUser(res.data))
      .catch(() => setUser(null));
    if (localMode) {
      finishLocalLogin()
        .then(async (token) => {
          if (!token) {
            return;
          }
          setAccessToken(token);
          await resumePendingAction();
        })
        .catch((error: unknown) => setProblem(problemDetail(error)));
    }
  }, []);

  async function acquireToken(kind: 'read' | 'write' | 'admin'): Promise<string | null> {
    if (localMode) {
      const existing = await finishLocalLogin();
      if (existing) {
        return existing;
      }
      const scopes = kind === 'admin'
        ? 'openid registration.read registration.admin'
        : kind === 'write'
          ? 'openid registration.read registration.write'
          : 'openid registration.read';
      await beginLocalLogin(scopes);
      return null;
    }
    const scopes = kind === 'admin' ? [adminScope] : kind === 'write' ? [writeScope] : [apiScope];
    return acquireApiToken(scopes);
  }

  async function callWithoutToken() {
    setProblem('');
    setAccessToken(null);
    try {
      await apiClient.get('/registrations');
      setApiResult('200 OK');
    } catch {
      setApiResult('401 Unauthorized. The SAML session is not accepted on /api/registrations.');
    }
  }

  async function callWithToken() {
    setProblem('');
    setBusy(true);
    try {
      const token = await acquireToken('read');
      if (!token) {
        return;
      }
      setAccessToken(token);
      const res = await apiClient.get('/registrations');
      setItems(res.data.items ?? []);
      setApiResult(`200 OK (${res.data.protocol}, scopes: ${res.data.scopes})`);
    } catch (error) {
      setProblem(problemDetail(error));
    } finally {
      setBusy(false);
    }
  }

  async function refreshList() {
    const res = await apiClient.get('/registrations');
    setItems(res.data.items ?? []);
    setApiResult(`200 OK (${res.data.protocol}, scopes: ${res.data.scopes})`);
  }

  async function resumePendingAction() {
    const action = sessionStorage.getItem('pending_action');
    const pendingName = sessionStorage.getItem('pending_service');
    const pendingId = sessionStorage.getItem('pending_id');
    sessionStorage.removeItem('pending_action');
    sessionStorage.removeItem('pending_service');
    sessionStorage.removeItem('pending_id');
    if (action === 'create' && pendingName) {
      await apiClient.post('/registrations', { serviceName: pendingName });
      setServiceName('');
    } else if (action === 'delete' && pendingId) {
      await apiClient.delete(`/registrations/${pendingId}`);
    } else if (action === 'approve' && pendingId) {
      await apiClient.post(`/registrations/admin/${pendingId}/approve`);
      setAdminReady(true);
    } else if (action === 'audit') {
      const res = await apiClient.get('/registrations/admin/audit');
      setApiResult(`Audit total: ${res.data.totalRegistrations}`);
      setAdminReady(true);
      return;
    }
    await refreshList();
  }

  async function createRecord(event: FormEvent) {
    event.preventDefault();
    setProblem('');
    setBusy(true);
    try {
      if (localMode) {
        sessionStorage.setItem('pending_action', 'create');
        sessionStorage.setItem('pending_service', serviceName);
      }
      const token = await acquireToken('write');
      if (!token) {
        return;
      }
      setAccessToken(token);
      await apiClient.post('/registrations', { serviceName });
      const list = await acquireToken('read');
      if (list) {
        setAccessToken(list);
        await refreshList();
      }
      setServiceName('');
      sessionStorage.removeItem('pending_action');
      sessionStorage.removeItem('pending_service');
    } catch (error) {
      setProblem(problemDetail(error));
    } finally {
      setBusy(false);
    }
  }

  async function loadAudit() {
    setProblem('');
    try {
      if (localMode) {
        sessionStorage.setItem('pending_action', 'audit');
      }
      const token = await acquireToken('admin');
      if (!token) {
        return;
      }
      setAccessToken(token);
      const res = await apiClient.get('/registrations/admin/audit');
      setApiResult(`Audit total: ${res.data.totalRegistrations}`);
      setAdminReady(true);
      sessionStorage.removeItem('pending_action');
    } catch (error) {
      setProblem(problemDetail(error));
    }
  }

  async function deleteRecord(id: string) {
    setProblem('');
    setBusy(true);
    try {
      if (localMode) {
        sessionStorage.setItem('pending_action', 'delete');
        sessionStorage.setItem('pending_id', id);
      }
      const token = await acquireToken('write');
      if (!token) {
        return;
      }
      setAccessToken(token);
      await apiClient.delete(`/registrations/${id}`);
      const list = await acquireToken('read');
      if (list) {
        setAccessToken(list);
        await refreshList();
      }
      sessionStorage.removeItem('pending_action');
      sessionStorage.removeItem('pending_id');
    } catch (error) {
      setProblem(problemDetail(error));
    } finally {
      setBusy(false);
    }
  }

  async function approveRecord(id: string) {
    setProblem('');
    setBusy(true);
    try {
      if (localMode) {
        sessionStorage.setItem('pending_action', 'approve');
        sessionStorage.setItem('pending_id', id);
      }
      const token = await acquireToken('admin');
      if (!token) {
        return;
      }
      setAccessToken(token);
      await apiClient.post(`/registrations/admin/${id}/approve`);
      setAdminReady(true);
      const list = await acquireToken('read');
      if (list) {
        setAccessToken(list);
        await refreshList();
      }
      sessionStorage.removeItem('pending_action');
      sessionStorage.removeItem('pending_id');
    } catch (error) {
      setProblem(problemDetail(error));
    } finally {
      setBusy(false);
    }
  }

  async function signOut() {
    setAccessToken(null);
    try {
      const response = await samlLogout();
      setUser(null);
      setItems([]);
      setApiResult('');
      setAdminReady(false);
      const location = response.headers.location as string | undefined;
      if (location) {
        window.location.assign(location);
      }
    } catch (error) {
      setProblem(problemDetail(error));
    }
  }

  return (
    <>
      <header className="header">
        <div className="wordmark">Control Center</div>
        {user && (
          <div className="signed-in">
            <HumanAvatar />
            <span>{user.name}</span>
          </div>
        )}
      </header>
      <main className="page">
        <h1>Azure SAML OAuth</h1>
        <p className="tagline">Sign in with SAML 2.0. Call registration APIs with OAuth 2.0.</p>
        <div className="cards">
          <ProtocolCompareCard title="1. SAML 2.0">
            <p>{protocols[0]?.whyNeeded ?? 'Enterprise SSO, XML signature validation, replay protection, and Single Logout.'}</p>
            {user ? (
              <div>
                <p>Authenticated as <strong>{user.name}</strong> via <code>{user.idp}</code></p>
                <p>Authorities: <code>{user.authorities.join(', ')}</code></p>
                <button type="button" onClick={() => { void signOut(); }}>Single Logout (SLO)</button>
              </div>
            ) : (
              <a href="/saml2/authenticate/azure">
                <button type="button">
                  {localMode ? 'Sign in with local IdP (SAML 2.0)' : 'Sign in with Entra ID (SAML 2.0)'}
                </button>
              </a>
            )}
          </ProtocolCompareCard>
          <ProtocolCompareCard title="2. OAuth 2.0">
            <p>{protocols[1]?.whyNeeded ?? 'Short-lived Bearer JWT with registration.read, registration.write, and registration.admin.'}</p>
            <div className="stack">
              <button type="button" onClick={() => { void callWithoutToken(); }}>
                Test /api/registrations without Bearer Token
              </button>
              <button type="button" disabled={busy} onClick={() => { void callWithToken(); }}>
                Get token and call /api/registrations
              </button>
            </div>
            {apiResult && <p className="ok"><code>{apiResult}</code></p>}
          </ProtocolCompareCard>
        </div>
        {user && (
          <section className="card">
            <h2>Registrations</h2>
            <ul>
              {items.map((item) => (
                <li key={item.id}>
                  {item.id} — {item.serviceName} ({item.status})
                  <button type="button" disabled={busy} onClick={() => { void deleteRecord(item.id); }}>
                    Delete
                  </button>
                  {adminReady && item.status === 'PENDING_REVIEW' && (
                    <button type="button" disabled={busy} onClick={() => { void approveRecord(item.id); }}>
                      Approve
                    </button>
                  )}
                </li>
              ))}
            </ul>
            <form onSubmit={(event) => { void createRecord(event); }}>
              <label htmlFor="serviceName">Service name</label>
              <input
                id="serviceName"
                value={serviceName}
                onChange={(event) => setServiceName(event.target.value)}
                minLength={2}
                maxLength={80}
                required
              />
              <div className="stack">
                <button type="submit" disabled={busy}>{busy ? 'Processing...' : 'Create registration'}</button>
                <button type="button" onClick={() => { void loadAudit(); }}>Admin audit</button>
              </div>
            </form>
          </section>
        )}
        {problem && <p className="alert" role="alert">{problem}</p>}
      </main>
      <footer className="footer">SAML 2.0 session and OAuth 2.0 scoped APIs</footer>
    </>
  );
}

export default App;
