const GATEWAY_BASE = 'http://localhost:8080';
const AI_ENGINE_BASE = 'http://localhost:8000';

export const DEFAULT_ALICE_ID = 'e4b52e6e-7b7e-4071-87a3-832f2ec43201';
export const DEFAULT_BUDGETLY_ID = 'b0123456-7b7e-4071-87a3-832f2ec43202';

let cachedToken = null;
let tokenExpiresAt = 0;

export async function getAliceToken(forceRefresh = false) {
  const now = Date.now();
  if (!forceRefresh && cachedToken && tokenExpiresAt > now + 30000) {
    return cachedToken;
  }
  try {
    const params = new URLSearchParams();
    params.append('client_id', 'gateway-client');
    params.append('grant_type', 'password');
    params.append('username', 'alice');
    params.append('password', 'password123');

    const res = await fetch('http://localhost:8085/realms/consent-gateway/protocol/openid-connect/token', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: params
    });
    if (res.ok) {
      const data = await res.json();
      cachedToken = data.access_token;
      tokenExpiresAt = now + (data.expires_in || 3600) * 1000;
      return cachedToken;
    }
  } catch (err) {
    console.warn('Keycloak offline or uncontactable, fallback to standalone simulation mode:', err);
  }
  return cachedToken || null;
}

export async function ensureValidToken(token) {
  if (typeof token === 'string' && token && token !== 'demo-token-alice' && !token.startsWith('[object')) {
    return token;
  }
  return await getAliceToken();
}

// In-memory mock state for standalone Sprint 2 frontend demo
let mockConsents = [
  {
    id: 'c101-5b7e-4071-87a3-832f2ec43201',
    userId: DEFAULT_ALICE_ID,
    appId: DEFAULT_BUDGETLY_ID,
    appName: 'Budgetly',
    appCategory: 'personal_finance',
    requestedScopes: ['accounts:read', 'balances:read'],
    grantedScopes: ['accounts:read', 'balances:read'],
    status: 'active',
    grantedAt: new Date(Date.now() - 3600000 * 24 * 5).toISOString(),
    expiresAt: new Date(Date.now() + 3600000 * 24 * 25).toISOString(),
    lastAccessedAt: new Date(Date.now() - 3600000 * 2).toISOString()
  },
  {
    id: 'c102-5b7e-4071-87a3-832f2ec43202',
    userId: DEFAULT_ALICE_ID,
    appId: 'b0123456-7b7e-4071-87a3-832f2ec43203',
    appName: 'TaxOptimizer',
    appCategory: 'tax_preparation',
    requestedScopes: ['accounts:read', 'transactions:read'],
    grantedScopes: ['accounts:read', 'transactions:read'],
    status: 'active',
    grantedAt: new Date(Date.now() - 3600000 * 24 * 12).toISOString(),
    expiresAt: new Date(Date.now() + 3600000 * 24 * 18).toISOString(),
    lastAccessedAt: new Date(Date.now() - 3600000 * 18).toISOString()
  },
  {
    id: 'c103-5b7e-4071-87a3-832f2ec43203',
    userId: DEFAULT_ALICE_ID,
    appId: 'b0123456-7b7e-4071-87a3-832f2ec43204',
    appName: 'CryptoPulse',
    appCategory: 'crypto_trading',
    requestedScopes: ['accounts:read', 'payments:write'],
    grantedScopes: ['accounts:read'],
    status: 'revoked',
    grantedAt: new Date(Date.now() - 3600000 * 24 * 40).toISOString(),
    expiresAt: new Date(Date.now() - 3600000 * 24 * 10).toISOString(),
    lastAccessedAt: new Date(Date.now() - 3600000 * 24 * 15).toISOString()
  }
];

let mockAuditLogs = [
  {
    id: 'a001',
    action: 'CONSENT_GRANTED',
    actor: 'user:alice',
    target: 'app:budgetly',
    details: 'Granted scopes: [accounts:read, balances:read]',
    timestamp: new Date(Date.now() - 3600000 * 24 * 5).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
  },
  {
    id: 'a002',
    action: 'RESOURCE_ACCESS_ALLOWED',
    actor: 'user:alice',
    target: 'financial_resource:account_123',
    details: 'Zero Trust Gate 1 & 2 & 3 checks passed (200 OK)',
    timestamp: new Date(Date.now() - 3600000 * 2).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
  },
  {
    id: 'a003',
    action: 'CONSENT_REVOKED',
    actor: 'user:alice',
    target: 'app:cryptopulse',
    details: 'Revoked by user - OpenFGA tuple deleted',
    timestamp: new Date(Date.now() - 3600000 * 24 * 15).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
  }
];

export async function fetchConsents(token) {
  const activeToken = await ensureValidToken(token);
  try {
    const res = await fetch(`${GATEWAY_BASE}/consents?userId=${DEFAULT_ALICE_ID}`, {
      headers: activeToken ? { Authorization: `Bearer ${activeToken}` } : {}
    });
    if (res.ok) {
      const data = await res.json();
      return { data, isLive: true };
    }
    if (res.status === 401 || res.status === 403) {
      const freshToken = await getAliceToken(true);
      if (freshToken) {
        const retryRes = await fetch(`${GATEWAY_BASE}/consents?userId=${DEFAULT_ALICE_ID}`, {
          headers: { Authorization: `Bearer ${freshToken}` }
        });
        if (retryRes.ok) {
          const data = await retryRes.json();
          return { data, isLive: true };
        }
      }
    }
  } catch (err) {
    // Backend offline, fallback to mock
  }
  return { data: [...mockConsents], isLive: false };
}

export async function createConsent(payload, token) {
  const activeToken = await ensureValidToken(token);
  try {
    const res = await fetch(`${GATEWAY_BASE}/consents`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...(activeToken ? { Authorization: `Bearer ${activeToken}` } : {})
      },
      body: JSON.stringify(payload)
    });
    if (res.ok) {
      const created = await res.json();
      return { data: created, isLive: true };
    }
  } catch (err) {
    // Backend offline, fallback to mock
  }

  const newConsent = {
    id: 'c' + Date.now(),
    userId: payload.userId || DEFAULT_ALICE_ID,
    appId: payload.appId || DEFAULT_BUDGETLY_ID,
    appName: payload.appName || 'Simulated App',
    appCategory: payload.appCategory || 'personal_finance',
    requestedScopes: payload.requestedScopes || ['accounts:read'],
    grantedScopes: payload.requestedScopes || ['accounts:read'],
    status: 'active',
    grantedAt: new Date().toISOString(),
    expiresAt: new Date(Date.now() + 3600000 * 24 * (payload.durationDays || 30)).toISOString(),
    lastAccessedAt: null
  };

  mockConsents = [newConsent, ...mockConsents];
  mockAuditLogs = [
    {
      id: 'a' + Date.now(),
      action: 'CONSENT_GRANTED',
      actor: 'user:alice',
      target: `app:${newConsent.appName.toLowerCase()}`,
      details: `Granted scopes: [${newConsent.grantedScopes.join(', ')}]`,
      timestamp: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
    },
    ...mockAuditLogs
  ];

  return { data: newConsent, isLive: false };
}

export async function revokeConsent(consentId, token, resourceId = 'account_123') {
  const activeToken = await ensureValidToken(token);
  try {
    const res = await fetch(`${GATEWAY_BASE}/consents/${consentId}?resourceId=${resourceId}`, {
      method: 'DELETE',
      headers: activeToken ? { Authorization: `Bearer ${activeToken}` } : {}
    });
    if (res.ok) {
      const revoked = await res.json();
      return { data: revoked, isLive: true };
    }
  } catch (err) {
    // Backend offline, fallback to mock
  }

  const existing = mockConsents.find(c => c.id === consentId);
  if (existing) {
    existing.status = 'revoked';
    mockAuditLogs = [
      {
        id: 'a' + Date.now(),
        action: 'CONSENT_REVOKED',
        actor: 'user:alice',
        target: `app:${existing.appName.toLowerCase()}`,
        details: 'OpenFGA Zanzibar tuple removed, PostgreSQL status updated to revoked',
        timestamp: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
      },
      ...mockAuditLogs
    ];
    return { data: { ...existing }, isLive: false };
  }
  throw new Error('Consent not found');
}

export async function testGatewayAccess(resourceId, token, appHeader) {
  try {
    const headers = {};
    if (token) {
      const activeToken = await ensureValidToken(token);
      headers['Authorization'] = `Bearer ${activeToken}`;
    }
    if (appHeader) headers['X-App-Id'] = appHeader;

    const res = await fetch(`${GATEWAY_BASE}/resource/${resourceId}`, { headers });
    const json = await res.json();
    return {
      status: res.status,
      ok: res.ok,
      data: json,
      isLive: true
    };
  } catch (err) {
    // In mock mode, evaluate based on mock state
    const isAliceAuthorized = (resourceId === 'account_123');
    const hasToken = Boolean(token);
    const activeConsent = mockConsents.find(c => c.status === 'active' && c.appName.toLowerCase() === (appHeader || 'budgetly').toLowerCase());

    if (!hasToken) {
      return {
        status: 403,
        ok: false,
        data: {
          error: 'invalid_token',
          message: 'Zero Trust Gate 1: No bearer token provided in request header',
          status: 403
        },
        isLive: false
      };
    }

    if (!isAliceAuthorized) {
      return {
        status: 403,
        ok: false,
        data: {
          error: 'not_authorized',
          message: `Zero Trust Gate 2 check failed: ReBAC policy denied access to 'financial_resource:${resourceId}'`,
          status: 403
        },
        isLive: false
      };
    }

    if (!activeConsent) {
      return {
        status: 403,
        ok: false,
        data: {
          error: 'consent_revoked',
          message: 'Zero Trust Gate 3 check failed: Consent has been revoked in database',
          status: 403
        },
        isLive: false
      };
    }

    return {
      status: 200,
      ok: true,
      data: {
        status: 'AUTHORIZED',
        resourceId,
        caller: appHeader ? `app:${appHeader}` : 'user:alice',
        message: 'Zero Trust Gates 1, 2, and 3 PASSED: Access granted to financial account.',
        data: {
          accountNumber: '****-****-4921',
          balance: 14250.75,
          currency: 'USD',
          accountType: 'Checking'
        }
      },
      isLive: false
    };
  }
}

export async function scoreWithAI(appId, appCategory, requestedScopes, userHistory) {
  try {
    const res = await fetch(`${AI_ENGINE_BASE}/score`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        app_id: appId,
        app_category: appCategory,
        requested_scopes: requestedScopes,
        user_history: userHistory
      })
    });
    if (res.ok) {
      return await res.json();
    }
  } catch (err) {
    // If AI service offline, perform local rule evaluation
  }

  // Fallback local rule evaluator matching Python service
  const isFirstTime = (userHistory?.prior_apps_count || 0) === 0;
  const count = requestedScopes.length;
  const hasWrite = requestedScopes.some(s => s.includes(':write'));

  let score = 0.15;
  const flags = [];

  if (isFirstTime) {
    score += 0.20;
    flags.push('first_time_app_request');
  }
  if (count > 3) {
    score += 0.25;
    flags.push('excessive_scope_requested');
  }
  if (hasWrite) {
    score += 0.30;
    flags.push('sensitive_write_permission_requested');
  }

  score = Math.min(0.95, Math.max(0.1, Number(score.toFixed(2))));
  const risk_level = score >= 0.65 ? 'HIGH' : (score >= 0.35 ? 'MEDIUM' : 'LOW');

  let recommended = [...requestedScopes];
  if (count > 3 && isFirstTime) {
    recommended = requestedScopes.filter(s => ['accounts:read', 'balances:read'].includes(s));
    if (recommended.length === 0) recommended = ['accounts:read'];
    flags.push('least_privilege_minimal_read_enforced');
  }
  if (score >= 0.65 && hasWrite) {
    recommended = recommended.filter(s => !s.includes(':write'));
    flags.push('sensitive_scopes_trimmed_due_to_risk');
  }

  return {
    recommended_scopes: recommended,
    suggested_duration_days: risk_level === 'HIGH' ? 7 : (risk_level === 'MEDIUM' ? 30 : 90),
    risk_score: score,
    risk_level,
    flags
  };
}

export async function fetchAuditLogs(token, action, actorId) {
  const activeToken = await ensureValidToken(token);
  try {
    let url = `${GATEWAY_BASE}/audit/events?limit=100`;
    if (action && action !== 'ALL') url += `&action=${encodeURIComponent(action)}`;
    if (actorId) url += `&actorId=${encodeURIComponent(actorId)}`;

    const res = await fetch(url, {
      headers: activeToken ? { Authorization: `Bearer ${activeToken}` } : {}
    });
    if (res.ok) {
      const data = await res.json();
      const formatted = data.map(e => ({
        id: e.id,
        action: e.action,
        actor: e.actorId ? `user:${e.actorId.toString().substring(0, 8)}` : 'user:alice',
        target: e.targetId ? `target:${e.targetId.toString().substring(0, 8)}` : 'financial_resource:account_123',
        details: typeof e.details === 'string' ? e.details : JSON.stringify(e.details),
        timestamp: new Date(e.timestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })
      }));
      return { data: formatted, isLive: true };
    }
  } catch (err) {
    // Backend offline, fallback to mock
  }

  let filtered = [...mockAuditLogs];
  if (action && action !== 'ALL') {
    filtered = filtered.filter(l => l.action.toLowerCase() === action.toLowerCase());
  }
  return { data: filtered, isLive: false };
}

export function getAuditLogs() {
  return [...mockAuditLogs];
}

