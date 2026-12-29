import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { expect, it } from 'vitest'
import LienRetour from './LienRetour.jsx'

it('mène à la page demandée et cache la flèche aux lecteurs d\'écran', () => {
  render(<MemoryRouter><LienRetour to="/createurs/3">Retour au profil</LienRetour></MemoryRouter>)

  const lien = screen.getByRole('link', { name: 'Retour au profil' })
  expect(lien).toHaveAttribute('href', '/createurs/3')
  expect(lien.querySelector('svg').parentElement).toHaveAttribute('aria-hidden', 'true')
})
