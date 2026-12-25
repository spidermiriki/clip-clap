import { useEffect, useRef, useState } from 'react'
import { useAuth } from 'react-oidc-context'
import { Link, Outlet } from 'react-router-dom'
import { getJson } from './api'
import './App.css'
import { roleFromProfile } from './auth/role'

/** Titre du ProblemDetail renvoyé par le module users pour un compte suspendu (contrat de #174). */
const TITRE_COMPTE_SUSPENDU = 'Compte suspendu'

// Mise en page commune : navigation et connexion/déconnexion (#11). Le design complet des
// écrans et la protection des routes par rôle arrivent avec #16.
function App() {
  const auth = useAuth()

  // Compte local (#97) : GET /api/users/me crée la ligne `users` si le token porte déjà un rôle.
  // Un seul appel par utilisateur connecté (clé : le sub), même si le token est renouvelé.
  const sub = auth.user?.profile?.sub
  const token = auth.user?.access_token
  const aSynchroniser = auth.isAuthenticated && Boolean(sub) && Boolean(token)
  const subDemande = useRef(null)
  const [subSynchronise, setSubSynchronise] = useState(null)
  // Compte suspendu par l'administrateur (#174) : /api/users/me répond 403 « Compte suspendu »
  const [subSuspendu, setSubSuspendu] = useState(null)

  useEffect(() => {
    if (!aSynchroniser || subDemande.current === sub) return
    subDemande.current = sub
    getJson('/api/users/me', token)
      .catch((err) => {
        if (err?.status === 403 && err.title === TITRE_COMPTE_SUSPENDU) {
          setSubSuspendu(sub)
        } else {
          console.error('Création du compte local impossible (GET /api/users/me) :', err)
        }
      })
      .finally(() => setSubSynchronise(sub))
  }, [aSynchroniser, sub, token])

  // Les pages attendent la fin de l'appel (réussi ou non) : sinon « Mon profil » pourrait
  // interroger le backend avant la création du compte local et recevoir un 404
  const compteEnCours = aSynchroniser && subSynchronise !== sub

  if (auth.isLoading) {
    return <main className="auth-page"><p>Chargement…</p></main>
  }

  if (aSynchroniser && subSuspendu === sub) {
    return (
      <main className="auth-page">
        <h1>Votre compte est suspendu</h1>
        <p>
          Un administrateur a suspendu votre compte : vous ne pouvez plus utiliser Clic &amp; Clap pour le moment.
          Vos données sont conservées et redeviendront accessibles si le compte est réactivé.
        </p>
        <button type="button" onClick={() => auth.signoutRedirect()}>Se déconnecter</button>
      </main>
    )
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

  return (
    <>
      <nav className="app-nav">
        <Link to="/">Galerie</Link>
        {auth.isAuthenticated ? (
          <>
            {roleFromProfile(auth.user?.profile) === 'CREATOR' && (
              <>
                <Link to="/tableau-de-bord">Tableau de bord</Link>
                <Link to="/mon-profil">Mon profil</Link>
                <Link to="/mes-albums">Mes albums</Link>
                <Link to="/mes-prestations">Mes prestations</Link>
                <Link to="/mes-disponibilites">Mes disponibilités</Link>
              </>
            )}
            {roleFromProfile(auth.user?.profile) === 'CLIENT' && (
              <Link to="/mes-reservations">Mes réservations</Link>
            )}
            {roleFromProfile(auth.user?.profile) === 'ADMIN' && <Link to="/admin">Back-office</Link>}
            <span>{auth.user?.profile.email}</span>
            <button type="button" className="link" onClick={() => auth.signoutRedirect()}>
              Se déconnecter
            </button>
          </>
        ) : (
          <>
            <button type="button" className="link" onClick={() => auth.signinRedirect()}>
              Connexion
            </button>
            <Link to="/inscription">Inscription</Link>
          </>
        )}
      </nav>
      {compteEnCours ? <main className="auth-page"><p>Chargement…</p></main> : <Outlet />}
    </>
  )
}

export default App
