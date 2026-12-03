import Keycloak from 'keycloak-js';

const KEYCLOAK_CONFIG = {
  url: 'http://localhost:8085',
  realm: 'consent-gateway',
  clientId: 'gateway-client'
};

let keycloakInstance = null;

export const initKeycloak = async (onAuthenticatedCallback) => {
  try {
    keycloakInstance = new Keycloak(KEYCLOAK_CONFIG);
    const authenticated = await keycloakInstance.init({
      onLoad: 'check-sso',
      silentCheckSsoRedirectUri: window.location.origin + '/silent-check-sso.html',
      pkceMethod: 'S256'
    });

    if (authenticated) {
      if (onAuthenticatedCallback) onAuthenticatedCallback(keycloakInstance);
      return keycloakInstance;
    }
  } catch (error) {
    console.warn('Keycloak server unavailable at http://localhost:8085, running in standalone/demo mode:', error);
  }
  return null;
};

export const getKeycloak = () => keycloakInstance;

export const doLogin = () => {
  if (keycloakInstance) {
    keycloakInstance.login();
  }
};

export const doLogout = () => {
  if (keycloakInstance) {
    keycloakInstance.logout();
  }
};
