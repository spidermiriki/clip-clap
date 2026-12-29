import { useEffect, useRef, useState } from 'react'
import { useAuth } from 'react-oidc-context'
import { Link, NavLink, Outlet } from 'react-router-dom'
import { getJson } from './api'
import './App.css'
import { roleFromProfile } from './auth/role'
import ChoixPalette from './components/ChoixPalette'
import { useEffetsSouris } from './useEffetsSouris'

// Liens propres à chaque rôle, dans l'ordre d'affichage
const LIENS_PAR_ROLE = {
  CREATOR: [
    { to: '/tableau-de-bord', libelle: 'Tableau de bord' },
    { to: '/mon-profil', libelle: 'Mon profil' },
    { to: '/mes-albums', libelle: 'Mes albums' },
    { to: '/mes-prestations', libelle: 'Mes prestations' },
    { to: '/mes-disponibilites', libelle: 'Mes disponibilités' },
  ],
  CLIENT: [{ to: '/mes-reservations', libelle: 'Mes réservations' }],
  ADMIN: [{ to: '/admin', libelle: 'Back-office' }],
}

// Mise en page commune : navigation et connexion/déconnexion (#11). Le design complet des
// écrans et la protection des routes par rôle arrivent avec #16.
function App() {
  const auth = useAuth()
  useEffetsSouris()
  const [menuOuvert, setMenuOuvert] = useState(false)

  // Compte local (#97) : GET /api/users/me crée la ligne `users` si le token porte déjà un rôle.
  // Un seul appel par utilisateur connecté (clé : le sub), même si le token est renouvelé.
  const sub = auth.user?.profile?.sub
  const token = auth.user?.access_token
  const aSynchroniser = auth.isAuthenticated && Boolean(sub) && Boolean(token)
  const subDemande = useRef(null)
  const [subSynchronise, setSubSynchronise] = useState(null)

  useEffect(() => {
    if (!aSynchroniser || subDemande.current === sub) return
    subDemande.current = sub
    getJson('/api/users/me', token)
      .catch((err) => console.error('Création du compte local impossible (GET /api/users/me) :', err))
      .finally(() => setSubSynchronise(sub))
  }, [aSynchroniser, sub, token])

  // Les pages attendent la fin de l'appel (réussi ou non) : sinon « Mon profil » pourrait
  // interroger le backend avant la création du compte local et recevoir un 404
  const compteEnCours = aSynchroniser && subSynchronise !== sub

  if (auth.isLoading) {
    return <main className="auth-page"><p>Chargement…</p></main>
  }

  if (auth.error) {
    return (
      <main className="auth-page">
        <h1>Connexion impossible</h1>
        <p className="auth-error">{auth.error.message}</p>
        <button type="button" onClick={() => auth.signinRedirect()}>Réessayer</button>
      </main>
    )
  }

  const role = roleFromProfile(auth.user?.profile)
  const fermerMenu = () => setMenuOuvert(false)

  return (
    <>
      <nav className={`app-nav${auth.isAuthenticated ? '' : ' app-nav--visiteur'}`} aria-label="Navigation principale">
        <div className="app-nav__barre">
          <Link to="/" className="app-nav__marque" onClick={fermerMenu}>Clic <span>&amp;</span> Clap</Link>
          {/* Petits écrans seulement (App.css) */}
          <button
            type="button"
            className="app-nav__bouton"
            aria-expanded={menuOuvert}
            aria-controls="menu-principal"
            onClick={() => setMenuOuvert((ouvert) => !ouvert)}
          >
            {menuOuvert ? 'Fermer' : 'Menu'}
          </button>
          <div id="menu-principal" className={`app-nav__menu${menuOuvert ? ' app-nav__menu--ouvert' : ''}`}>
            <NavLink to="/" end onClick={fermerMenu}>Galerie</NavLink>
            {auth.isAuthenticated && (LIENS_PAR_ROLE[role] ?? []).map(({ to, libelle }) => (
              <NavLink key={to} to={to} onClick={fermerMenu}>{libelle}</NavLink>
            ))}
            <div className="app-nav__compte">
              {auth.isAuthenticated ? (
                <>
                  <span className="app-nav__email" title={auth.user?.profile.email}>{auth.user?.profile.email}</span>
                  <button type="button" className="link" onClick={() => auth.signoutRedirect()}>
                    Se déconnecter
                  </button>
                </>
              ) : (
                <>
                  <button type="button" className="link" onClick={() => auth.signinRedirect()}>
                    Connexion
                  </button>
                  <Link to="/inscription" className="app-nav__inscription" onClick={fermerMenu}>Inscription</Link>
                </>
              )}
            </div>
          </div>
        </div>
      </nav>
      {compteEnCours ? <main className="auth-page"><p>Chargement…</p></main> : <Outlet />}
      <ChoixPalette />
    </>
  )
}

export default App
