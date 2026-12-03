import React, { useState, useEffect } from 'react';
import {
  Shield,
  ShieldCheck,
  ShieldAlert,
  Lock,
  Unlock,
  Key,
  Cpu,
  RefreshCw,
  Trash2,
  CheckCircle2,
  AlertTriangle,
  XCircle,
  Activity,
  Layers,
  ArrowRight,
  User,
  Sliders,
  Calendar,
  Clock,
  Terminal,
  Database
} from 'lucide-react';
import {
  fetchConsents,
  createConsent,
  revokeConsent,
  testGatewayAccess,
  scoreWithAI,
  fetchAuditLogs,
  getAuditLogs,
  getAliceToken,
  DEFAULT_ALICE_ID,
  DEFAULT_BUDGETLY_ID
} from './services/api';
import './App.css';

export default function App() {
  const [activeTab, setActiveTab] = useState('consents');
  const [consents, setConsents] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);
  const [auditFilterAction, setAuditFilterAction] = useState('ALL');
  const [auditSearchText, setAuditSearchText] = useState('');
  const [selectedAuditLog, setSelectedAuditLog] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [liveMode, setLiveMode] = useState(false);
  const [token, setToken] = useState('demo-token-alice');
  const [statusMessage, setStatusMessage] = useState(null);
  const [lastRefreshedAt, setLastRefreshedAt] = useState(null);

  // App Simulator State
  const [simApp, setSimApp] = useState({
    name: 'Budgetly',
    category: 'personal_finance',
    scopes: ['accounts:read', 'balances:read', 'payments:write']
  });
  const [aiAnalysis, setAiAnalysis] = useState(null);
  const [isAnalyzing, setIsAnalyzing] = useState(false);

  // Dual Gate Verifier State
  const [gateTest, setGateTest] = useState({
    resourceId: 'account_123',
    includeToken: true,
    appHeader: 'budgetly'
  });
  const [gateResult, setGateResult] = useState(null);
  const [isVerifying, setIsVerifying] = useState(false);

  useEffect(() => {
    async function init() {
      const realToken = await getAliceToken();
      const activeToken = realToken || token;
      if (realToken) {
        setToken(realToken);
      }
      await loadConsents(false);
      await loadAudits(auditFilterAction, false);
    }
    init();
  }, []);

  const loadAudits = async (actionFilter = auditFilterAction, isManualClick = false) => {
    try {
      const res = await fetchAuditLogs(token, actionFilter, null);
      setAuditLogs(res.data);
      if (isManualClick) {
        setStatusMessage({
          type: 'success',
          text: `Audit trail refreshed from append-only ledger at ${new Date().toLocaleTimeString()}.`
        });
        setTimeout(() => setStatusMessage(null), 3500);
      }
    } catch (err) {
      console.error(err);
    }
  };

  const loadConsents = async (isManualClick = false) => {
    setIsLoading(true);
    const start = Date.now();
    try {
      const res = await fetchConsents(token);
      setConsents(res.data);
      setLiveMode(res.isLive);
      const timeStr = new Date().toLocaleTimeString();
      setLastRefreshedAt(timeStr);
      if (isManualClick) {
        setStatusMessage({
          type: 'success',
          text: `Consents refreshed from live PostgreSQL database (Port 8080) at ${timeStr}.`
        });
        setTimeout(() => setStatusMessage(null), 3500);
      }
    } catch (err) {
      console.error(err);
      if (isManualClick) {
        setStatusMessage({ type: 'error', text: 'Error refreshing consents: ' + err.message });
      }
    } finally {
      const elapsed = Date.now() - start;
      if (elapsed < 350) {
        await new Promise(r => setTimeout(r, 350 - elapsed));
      }
      setIsLoading(false);
    }
  };

  const handleRevoke = async (id, appName) => {
    try {
      await revokeConsent(id, token, 'account_123');
      setStatusMessage({
        type: 'success',
        text: `Consent for ${appName} successfully revoked. OpenFGA tuple deleted and PostgreSQL updated.`
      });
      await loadConsents();
      setAuditLogs(getAuditLogs());
      setTimeout(() => setStatusMessage(null), 4500);
    } catch (err) {
      setStatusMessage({ type: 'error', text: 'Failed to revoke consent: ' + err.message });
    }
  };

  const handleRunAiScore = async () => {
    setIsAnalyzing(true);
    try {
      const result = await scoreWithAI(
        DEFAULT_BUDGETLY_ID,
        simApp.category,
        simApp.scopes,
        { prior_apps_count: 0, avg_scope_breadth: 1.0, time_since_last_use: 0 }
      );
      setAiAnalysis(result);
    } catch (err) {
      console.error(err);
    } finally {
      setIsAnalyzing(false);
    }
  };

  const handleApproveConsent = async (useAiRecommended = false) => {
    const scopesToGrant = (useAiRecommended && aiAnalysis)
      ? aiAnalysis.recommended_scopes
      : simApp.scopes;

    const duration = (useAiRecommended && aiAnalysis)
      ? aiAnalysis.suggested_duration_days
      : 30;

    setIsLoading(true);
    try {
      await createConsent({
        userId: DEFAULT_ALICE_ID,
        appId: DEFAULT_BUDGETLY_ID,
        appName: simApp.name,
        appCategory: simApp.category,
        requestedScopes: scopesToGrant,
        durationDays: duration
      }, token);

      setStatusMessage({
        type: 'success',
        text: `Granted ${scopesToGrant.length} scopes to ${simApp.name}. OpenFGA Zanzibar tuple synchronized!`
      });
      setAiAnalysis(null);
      await loadConsents();
      setAuditLogs(getAuditLogs());
      setActiveTab('consents');
      setTimeout(() => setStatusMessage(null), 4500);
    } catch (err) {
      setStatusMessage({ type: 'error', text: 'Error creating consent: ' + err.message });
    } finally {
      setIsLoading(false);
    }
  };

  const handleVerifyDualGate = async () => {
    setIsVerifying(true);
    setGateResult(null);
    try {
      const activeAuthToken = gateTest.includeToken ? token : null;
      const res = await testGatewayAccess(gateTest.resourceId, activeAuthToken, gateTest.appHeader);
      setGateResult(res);
      setAuditLogs(getAuditLogs());
    } catch (err) {
      console.error(err);
    } finally {
      setIsVerifying(false);
    }
  };

  const toggleScope = (scope) => {
    setSimApp(prev => {
      const exists = prev.scopes.includes(scope);
      const nextScopes = exists
        ? prev.scopes.filter(s => s !== scope)
        : [...prev.scopes, scope];
      return { ...prev, scopes: nextScopes };
    });
    setAiAnalysis(null);
  };

  return (
    <div className="app-container">
      {/* Header */}
      <header className="app-header glass-panel">
        <div className="header-brand">
          <div className="logo-badge">
            <Shield className="logo-icon" />
          </div>
          <div>
            <h1 className="brand-title">Zero Trust Consent Gateway</h1>
            <p className="brand-subtitle">
              Dynamic Zanzibar ReBAC Authorization & AI Least Privilege Governance
            </p>
          </div>
        </div>

        <div className="header-meta">
          <div className="status-pill">
            <span className={`pulse-indicator ${liveMode ? 'pulse-green' : 'pulse-cyan'}`} />
            <span>{liveMode ? 'Gateway Live (Port 8080)' : 'Simulator / Standalone Demo'}</span>
          </div>

          <div className="user-profile">
            <div className="user-avatar">
              <User size={16} />
            </div>
            <div className="user-info">
              <span className="user-name">Alice Smith</span>
              <span className="user-role mono-font">user:alice</span>
            </div>
          </div>
        </div>
      </header>

      {/* Status banner */}
      {statusMessage && (
        <div className={`notification-banner ${statusMessage.type === 'error' ? 'banner-error' : 'banner-success'}`}>
          {statusMessage.type === 'error' ? <AlertTriangle size={18} /> : <CheckCircle2 size={18} />}
          <span>{statusMessage.text}</span>
        </div>
      )}

      {/* Navigation Tabs */}
      <nav className="tab-bar">
        <button
          className={`tab-btn ${activeTab === 'consents' ? 'tab-btn-active' : ''}`}
          onClick={() => setActiveTab('consents')}
        >
          <Layers size={17} />
          <span>Active Consents</span>
          <span className="tab-counter">{consents.filter(c => c.status === 'active').length}</span>
        </button>

        <button
          className={`tab-btn ${activeTab === 'simulate' ? 'tab-btn-active' : ''}`}
          onClick={() => setActiveTab('simulate')}
        >
          <Cpu size={17} />
          <span>AI Consent Advisor</span>
          <span className="badge badge-ai" style={{ fontSize: '0.65rem' }}>AI Powered</span>
        </button>

        <button
          className={`tab-btn ${activeTab === 'verify' ? 'tab-btn-active' : ''}`}
          onClick={() => setActiveTab('verify')}
        >
          <Terminal size={17} />
          <span>Dual-Gate Verifier</span>
        </button>

        <button
          className={`tab-btn ${activeTab === 'audit' ? 'tab-btn-active' : ''}`}
          onClick={() => setActiveTab('audit')}
        >
          <Activity size={17} />
          <span>Audit Stream</span>
          <span className="tab-counter">{auditLogs.length}</span>
        </button>
      </nav>

      {/* Main Content Area */}
      <main className="main-viewport">
        {/* TAB 1: ACTIVE CONSENTS */}
        {activeTab === 'consents' && (
          <div className="tab-content">
            <div className="section-header">
              <div>
                <h2>Granted Third-Party Application Consents</h2>
                <p className="section-description">
                  Synchronized with PostgreSQL DB records and OpenFGA Zanzibar relationship tuples. Revoking immediately removes access.
                </p>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
                {lastRefreshedAt && (
                  <span className="mono-font" style={{ fontSize: '0.78rem', color: 'var(--text-dim)' }}>
                    Synced: {lastRefreshedAt}
                  </span>
                )}
                <button className="btn btn-secondary" onClick={() => loadConsents(true)} disabled={isLoading}>
                  <RefreshCw size={15} className={isLoading ? 'spin-animation' : ''} />
                  <span>{isLoading ? 'Refreshing...' : 'Refresh'}</span>
                </button>
              </div>
            </div>

            <div className="metrics-grid">
              <div className="metric-card glass-panel">
                <div className="metric-icon metric-icon-green">
                  <ShieldCheck size={22} />
                </div>
                <div>
                  <div className="metric-value">{consents.filter(c => c.status === 'active').length}</div>
                  <div className="metric-label">Active Consents</div>
                </div>
              </div>

              <div className="metric-card glass-panel">
                <div className="metric-icon metric-icon-red">
                  <ShieldAlert size={22} />
                </div>
                <div>
                  <div className="metric-value">{consents.filter(c => c.status === 'revoked').length}</div>
                  <div className="metric-label">Revoked Consents</div>
                </div>
              </div>

              <div className="metric-card glass-panel">
                <div className="metric-icon metric-icon-cyan">
                  <Database size={22} />
                </div>
                <div>
                  <div className="metric-value">financial_resource:account_123</div>
                  <div className="metric-label">Target Protected Resource</div>
                </div>
              </div>
            </div>

            <div className="consents-grid">
              {consents.map(consent => {
                const isActive = consent.status === 'active';
                return (
                  <div key={consent.id} className={`consent-card glass-panel ${!isActive ? 'card-revoked' : ''}`}>
                    <div className="card-top">
                      <div className="app-badge-row">
                        <div className="app-avatar">{consent.appName.substring(0, 2).toUpperCase()}</div>
                        <div>
                          <h3 className="app-title">{consent.appName}</h3>
                          <span className="app-cat-label">{consent.appCategory || 'Third-Party App'}</span>
                        </div>
                      </div>
                      <span className={`badge ${isActive ? 'badge-active' : 'badge-revoked'}`}>
                        {isActive ? <Lock size={12} /> : <Unlock size={12} />}
                        {consent.status}
                      </span>
                    </div>

                    <div className="scopes-section">
                      <span className="section-mini-title">Granted Scopes</span>
                      <div className="scopes-chips">
                        {(consent.grantedScopes || []).map(scope => (
                          <span
                            key={scope}
                            className={`scope-chip ${scope.includes(':write') ? 'chip-write' : 'chip-read'}`}
                          >
                            {scope}
                          </span>
                        ))}
                      </div>
                    </div>

                    <div className="card-footer-meta">
                      <div className="meta-line">
                        <Calendar size={13} />
                        <span>Expires: {new Date(consent.expiresAt).toLocaleDateString()}</span>
                      </div>
                      <div className="meta-line">
                        <Clock size={13} />
                        <span>
                          {consent.lastAccessedAt
                            ? `Last used ${new Date(consent.lastAccessedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}`
                            : 'Not accessed yet'}
                        </span>
                      </div>
                    </div>

                    <div className="card-actions">
                      {isActive ? (
                        <button
                          className="btn btn-danger btn-full"
                          onClick={() => handleRevoke(consent.id, consent.appName)}
                        >
                          <Trash2 size={15} />
                          <span>Revoke Consent (Delete OpenFGA Tuple)</span>
                        </button>
                      ) : (
                        <div className="revoked-notice">
                          <XCircle size={15} />
                          <span>Access Terminated (Gate 2 & 3 Block)</span>
                        </div>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {/* TAB 2: AI APP REQUEST SIMULATOR */}
        {activeTab === 'simulate' && (
          <div className="tab-content">
            <div className="section-header">
              <div>
                <h2>AI-Driven Least Privilege Consent Advisor</h2>
                <p className="section-description">
                  Simulate a fintech app requesting permissions. The AI scoring model analyzes requested scope breadth, app category, and historical access to recommend safe permissions.
                </p>
              </div>
            </div>

            <div className="simulator-grid">
              {/* App Request Configurator */}
              <div className="glass-panel panel-padded">
                <h3 className="panel-title">
                  <Sliders size={18} />
                  <span>Configure App Permission Request</span>
                </h3>

                <div className="form-group">
                  <label>Simulated Fintech Application</label>
                  <select
                    className="custom-input"
                    value={simApp.name}
                    onChange={(e) => {
                      const name = e.target.value;
                      let cat = 'personal_finance';
                      if (name === 'CryptoPulse') cat = 'crypto_trading';
                      if (name === 'TaxOptimizer') cat = 'tax_preparation';
                      if (name === 'QuickLoan') cat = 'micro_lending';
                      setSimApp(prev => ({ ...prev, name, category: cat }));
                      setAiAnalysis(null);
                    }}
                  >
                    <option value="Budgetly">Budgetly (Personal Finance)</option>
                    <option value="TaxOptimizer">TaxOptimizer (Tax Prep)</option>
                    <option value="CryptoPulse">CryptoPulse (Crypto Trading - High Risk)</option>
                    <option value="QuickLoan">QuickLoan (Micro Lending)</option>
                  </select>
                </div>

                <div className="form-group">
                  <label>Requested Permissions (Scopes)</label>
                  <div className="checkbox-list">
                    {[
                      { id: 'accounts:read', name: 'accounts:read', desc: 'Read basic account info' },
                      { id: 'balances:read', name: 'balances:read', desc: 'View current account balance' },
                      { id: 'transactions:read', name: 'transactions:read', desc: 'Read transaction history' },
                      { id: 'identity:read', name: 'identity:read', desc: 'View user profile identity' },
                      { id: 'payments:write', name: 'payments:write', desc: 'Initiate external payments (High Risk)' },
                      { id: 'transfers:write', name: 'transfers:write', desc: 'Perform fund transfers (High Risk)' }
                    ].map(s => (
                      <label key={s.id} className="checkbox-item">
                        <input
                          type="checkbox"
                          checked={simApp.scopes.includes(s.id)}
                          onChange={() => toggleScope(s.id)}
                        />
                        <div className="checkbox-label">
                          <span className={`scope-pill ${s.id.includes(':write') ? 'pill-write' : 'pill-read'}`}>
                            {s.name}
                          </span>
                          <span className="checkbox-desc">{s.desc}</span>
                        </div>
                      </label>
                    ))}
                  </div>
                </div>

                <button
                  className="btn btn-violet btn-full"
                  onClick={handleRunAiScore}
                  disabled={isAnalyzing || simApp.scopes.length === 0}
                >
                  <Cpu size={16} className={isAnalyzing ? 'spin-animation' : ''} />
                  <span>{isAnalyzing ? 'Scoring Permissions...' : 'Run AI Risk & Scope Evaluation'}</span>
                </button>
              </div>

              {/* AI Recommendation Output */}
              <div className="glass-panel panel-padded">
                <h3 className="panel-title">
                  <Cpu size={18} />
                  <span>AI Risk Assessment & Recommendation</span>
                </h3>

                {aiAnalysis ? (
                  <div className="ai-results-card">
                    <div className="risk-score-display">
                      <div className={`risk-badge risk-${aiAnalysis.risk_level.toLowerCase()}`}>
                        {aiAnalysis.risk_level} RISK ({(aiAnalysis.risk_score * 100).toFixed(0)}%)
                      </div>
                      <p className="risk-explanation">
                        AI analyzed {simApp.scopes.length} requested scopes against {simApp.category} profile.
                      </p>
                    </div>

                    <div className="flags-box">
                      <span className="section-mini-title">Triggered Risk Flags:</span>
                      <div className="flags-list">
                        {aiAnalysis.flags.map(f => (
                          <span key={f} className="flag-tag">
                            <AlertTriangle size={12} />
                            {f.replace(/_/g, ' ')}
                          </span>
                        ))}
                      </div>
                    </div>

                    <div className="recommendation-comparison">
                      <div className="comp-col">
                        <span className="comp-label">Requested ({simApp.scopes.length}):</span>
                        <div className="comp-scopes">
                          {simApp.scopes.map(s => (
                            <span key={s} className="scope-chip chip-neutral">{s}</span>
                          ))}
                        </div>
                      </div>

                      <ArrowRight size={20} className="comp-arrow" />

                      <div className="comp-col">
                        <span className="comp-label">Recommended ({aiAnalysis.recommended_scopes.length}):</span>
                        <div className="comp-scopes">
                          {aiAnalysis.recommended_scopes.map(s => (
                            <span key={s} className="scope-chip chip-ai-recommended">{s}</span>
                          ))}
                        </div>
                      </div>
                    </div>

                    <div className="ai-duration-box">
                      <Clock size={16} />
                      <span>
                        Recommended Duration: <strong>{aiAnalysis.suggested_duration_days} Days</strong> (Least Privilege Window)
                      </span>
                    </div>

                    <div className="approval-button-group">
                      <button
                        className="btn btn-primary btn-full"
                        onClick={() => handleApproveConsent(true)}
                        disabled={isLoading}
                      >
                        <ShieldCheck size={16} />
                        <span>Approve Recommended Scopes (Least Privilege)</span>
                      </button>
                      <button
                        className="btn btn-secondary btn-full"
                        onClick={() => handleApproveConsent(false)}
                        disabled={isLoading}
                      >
                        <span>Approve Original Requested Scopes Anyway</span>
                      </button>
                    </div>
                  </div>
                ) : (
                  <div className="ai-empty-placeholder">
                    <Cpu size={44} className="placeholder-icon" />
                    <h4>Awaiting Evaluation</h4>
                    <p>Select application scopes on the left and click <strong>Run AI Evaluation</strong> to generate recommendations.</p>
                  </div>
                )}
              </div>
            </div>
          </div>
        )}

        {/* TAB 3: DUAL-GATE LIVE VERIFIER */}
        {activeTab === 'verify' && (
          <div className="tab-content">
            <div className="section-header">
              <div>
                <h2>Zero Trust Dual-Gate Verification Console</h2>
                <p className="section-description">
                  Test and prove Zero Trust enforcement against <code>GET /resource/{'{id}'}</code>. Every request must pass Gate 1 (Keycloak Token), Gate 2 (OpenFGA ReBAC Check), and Gate 3 (PostgreSQL Consent Status).
                </p>
              </div>
            </div>

            <div className="gate-verifier-grid">
              {/* Request Parameters Panel */}
              <div className="glass-panel panel-padded">
                <h3 className="panel-title">
                  <Terminal size={18} />
                  <span>Request Parameters</span>
                </h3>

                <div className="form-group">
                  <label>Target Financial Resource</label>
                  <select
                    className="custom-input mono-font"
                    value={gateTest.resourceId}
                    onChange={(e) => setGateTest(prev => ({ ...prev, resourceId: e.target.value }))}
                  >
                    <option value="account_123">account_123 (Authorized by policy)</option>
                    <option value="account_999">account_999 (Unauthorized - No tuple)</option>
                  </select>
                </div>

                <div className="form-group">
                  <label>Simulated Calling App (X-App-Id Header)</label>
                  <select
                    className="custom-input mono-font"
                    value={gateTest.appHeader}
                    onChange={(e) => setGateTest(prev => ({ ...prev, appHeader: e.target.value }))}
                  >
                    <option value="budgetly">budgetly</option>
                    <option value="taxoptimizer">taxoptimizer</option>
                    <option value="cryptopulse">cryptopulse (revoked)</option>
                    <option value="unknown_app">unknown_app</option>
                  </select>
                </div>

                <div className="form-group">
                  <label className="checkbox-item">
                    <input
                      type="checkbox"
                      checked={gateTest.includeToken}
                      onChange={(e) => setGateTest(prev => ({ ...prev, includeToken: e.target.checked }))}
                    />
                    <div className="checkbox-label">
                      <span>Attach Keycloak Bearer JWT (Authorization Header)</span>
                      <span className="checkbox-desc">Uncheck to test Gate 1 failure</span>
                    </div>
                  </label>
                </div>

                <button
                  className="btn btn-primary btn-full"
                  onClick={handleVerifyDualGate}
                  disabled={isVerifying}
                >
                  <Shield size={16} className={isVerifying ? 'spin-animation' : ''} />
                  <span>Execute Request to Gateway</span>
                </button>
              </div>

              {/* Execution Flow & Verification Details */}
              <div className="glass-panel panel-padded">
                <h3 className="panel-title">
                  <Layers size={18} />
                  <span>Dual-Gate Zero Trust Pipeline</span>
                </h3>

                {gateResult ? (
                  <div className="gate-flow-container">
                    {/* Gate 1 */}
                    <div className={`gate-step ${gateTest.includeToken ? 'gate-pass' : 'gate-fail'}`}>
                      <div className="gate-icon">
                        {gateTest.includeToken ? <CheckCircle2 size={20} /> : <XCircle size={20} />}
                      </div>
                      <div className="gate-info">
                        <div className="gate-name">Gate 1: Keycloak OIDC Token Authentication</div>
                        <div className="gate-desc">
                          {gateTest.includeToken
                            ? 'Valid cryptographic signature and unexpired token found'
                            : '403 Forbidden: Missing or invalid bearer token (invalid_token)'}
                        </div>
                      </div>
                    </div>

                    {/* Gate 2 */}
                    <div className={`gate-step ${
                      !gateTest.includeToken ? 'gate-skip' :
                      (gateResult.data?.error === 'not_authorized' ? 'gate-fail' : 'gate-pass')
                    }`}>
                      <div className="gate-icon">
                        {!gateTest.includeToken ? <MinusCircle size={20} /> :
                         (gateResult.data?.error === 'not_authorized' ? <XCircle size={20} /> : <CheckCircle2 size={20} />)}
                      </div>
                      <div className="gate-info">
                        <div className="gate-name">Gate 2: OpenFGA Zanzibar ReBAC Check</div>
                        <div className="gate-desc">
                          {!gateTest.includeToken
                            ? 'Skipped due to Gate 1 failure'
                            : (gateResult.data?.error === 'not_authorized'
                              ? '403 Forbidden: No "can_access" relationship tuple in Zanzibar'
                              : `Authorized relation: ${gateTest.appHeader ? `app:${gateTest.appHeader}` : 'user:alice'} -> ${gateTest.resourceId}`)}
                        </div>
                      </div>
                    </div>

                    {/* Gate 3 */}
                    <div className={`gate-step ${
                      !gateTest.includeToken || gateResult.data?.error === 'not_authorized' ? 'gate-skip' :
                      (gateResult.data?.error === 'consent_revoked' ? 'gate-fail' : 'gate-pass')
                    }`}>
                      <div className="gate-icon">
                        {!gateTest.includeToken || gateResult.data?.error === 'not_authorized' ? <MinusCircle size={20} /> :
                         (gateResult.data?.error === 'consent_revoked' ? <XCircle size={20} /> : <CheckCircle2 size={20} />)}
                      </div>
                      <div className="gate-info">
                        <div className="gate-name">Gate 3: PostgreSQL Database Belt-and-Suspenders Check</div>
                        <div className="gate-desc">
                          {gateResult.data?.error === 'consent_revoked'
                            ? '403 Forbidden: Consent record in PostgreSQL is REVOKED or EXPIRED'
                            : 'Consent verified as ACTIVE in PostgreSQL store'}
                        </div>
                      </div>
                    </div>

                    {/* Final Response Display */}
                    <div className="response-payload-box">
                      <div className="payload-header">
                        <span className="mono-font">HTTP {gateResult.status} {gateResult.ok ? 'OK' : 'FORBIDDEN'}</span>
                        <span className={`badge ${gateResult.ok ? 'badge-active' : 'badge-revoked'}`}>
                          {gateResult.ok ? 'ACCESS GRANTED' : 'ACCESS DENIED'}
                        </span>
                      </div>
                      <pre className="payload-content mono-font">
                        {JSON.stringify(gateResult.data, null, 2)}
                      </pre>
                    </div>
                  </div>
                ) : (
                  <div className="ai-empty-placeholder">
                    <Terminal size={44} className="placeholder-icon" />
                    <h4>Ready for Zero Trust Verification</h4>
                    <p>Select resource parameters and click <strong>Execute Request</strong> to observe the 3-gate pipeline decision.</p>
                  </div>
                )}
              </div>
            </div>
          </div>
        )}

        {/* TAB 4: AUDIT STREAM */}
        {activeTab === 'audit' && (
          <div className="tab-content">
            <div className="section-header">
              <div>
                <h2>Enterprise Audit Trail & Governance Log</h2>
                <p className="section-description">
                  Real-time append-only ledger capturing all consent grants, revocations, AI evaluations, and Zero Trust access decisions.
                </p>
              </div>
              <button
                className="btn btn-secondary"
                onClick={() => loadAudits(auditFilterAction, true)}
              >
                <RefreshCw size={15} />
                <span>Refresh Audit Log</span>
              </button>
            </div>

            {/* Filter Bar */}
            <div className="glass-panel panel-padded audit-filter-bar">
              <div className="filter-group">
                <label>Filter by Action</label>
                <select
                  className="custom-input mono-font"
                  value={auditFilterAction}
                  onChange={(e) => {
                    const action = e.target.value;
                    setAuditFilterAction(action);
                    loadAudits(action);
                  }}
                >
                  <option value="ALL">All Actions</option>
                  <option value="CONSENT_GRANTED">CONSENT_GRANTED</option>
                  <option value="CONSENT_REVOKED">CONSENT_REVOKED</option>
                  <option value="RESOURCE_ACCESS_ALLOWED">RESOURCE_ACCESS_ALLOWED</option>
                  <option value="ACCESS_DENIED_REBAC">ACCESS_DENIED_REBAC</option>
                  <option value="ACCESS_DENIED_REVOKED_CONSENT">ACCESS_DENIED_REVOKED_CONSENT</option>
                  <option value="CONSENT_EXPIRED">CONSENT_EXPIRED</option>
                  <option value="CONSENT_FLAGGED_STALE">CONSENT_FLAGGED_STALE</option>
                </select>
              </div>

              <div className="filter-group filter-group-grow">
                <label>Search Actor or Target</label>
                <input
                  type="text"
                  className="custom-input mono-font"
                  placeholder="e.g. alice, budgetly, account_123..."
                  value={auditSearchText}
                  onChange={(e) => setAuditSearchText(e.target.value)}
                />
              </div>
            </div>

            <div className="glass-panel panel-padded">
              <div className="audit-table-wrapper">
                <table className="audit-table">
                  <thead>
                    <tr>
                      <th>Time</th>
                      <th>Action</th>
                      <th>Actor</th>
                      <th>Target</th>
                      <th>Details</th>
                      <th>Inspect</th>
                    </tr>
                  </thead>
                  <tbody>
                    {auditLogs
                      .filter(l => {
                        if (!auditSearchText) return true;
                        const q = auditSearchText.toLowerCase();
                        return (l.actor || '').toLowerCase().includes(q) ||
                               (l.target || '').toLowerCase().includes(q) ||
                               (l.details || '').toLowerCase().includes(q);
                      })
                      .map((log) => (
                        <tr key={log.id}>
                          <td className="mono-font" style={{ color: 'var(--text-dim)', whiteSpace: 'nowrap' }}>
                            {log.timestamp}
                          </td>
                          <td>
                            <span className={`badge ${
                              log.action.includes('GRANTED') || log.action.includes('ALLOWED')
                                ? 'badge-active'
                                : 'badge-revoked'
                            }`}>
                              {log.action}
                            </span>
                          </td>
                          <td className="mono-font">{log.actor}</td>
                          <td className="mono-font">{log.target}</td>
                          <td style={{ color: 'var(--text-muted)', maxWidth: '350px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                            {log.details}
                          </td>
                          <td>
                            <button
                              className="btn btn-secondary"
                              style={{ padding: '4px 10px', fontSize: '0.74rem' }}
                              onClick={() => setSelectedAuditLog(log)}
                            >
                              JSON
                            </button>
                          </td>
                        </tr>
                      ))}
                  </tbody>
                </table>
              </div>
            </div>

            {/* Audit Details Modal */}
            {selectedAuditLog && (
              <div className="modal-backdrop" onClick={() => setSelectedAuditLog(null)}>
                <div className="modal-content glass-panel" onClick={(e) => e.stopPropagation()}>
                  <div className="modal-header">
                    <h3>Audit Event: {selectedAuditLog.action}</h3>
                    <button className="btn btn-secondary" onClick={() => setSelectedAuditLog(null)}>✕</button>
                  </div>
                  <pre className="payload-content mono-font" style={{ maxHeight: '350px' }}>
                    {(() => {
                      try {
                        return JSON.stringify(JSON.parse(selectedAuditLog.details), null, 2);
                      } catch {
                        return selectedAuditLog.details;
                      }
                    })()}
                  </pre>
                </div>
              </div>
            )}
          </div>
        )}
      </main>
    </div>
  );
}

function MinusCircle(props) {
  return (
    <svg width={props.size || 24} height={props.size || 24} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" style={{ opacity: 0.4 }}>
      <circle cx="12" cy="12" r="10"/>
      <line x1="8" y1="12" x2="16" y2="12"/>
    </svg>
  );
}
