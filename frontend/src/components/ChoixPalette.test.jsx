import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, expect, it } from 'vitest'
import { paletteEnregistree } from '../palettes'
import ChoixPalette from './ChoixPalette'

beforeEach(() => localStorage.clear())
afterEach(() => {
  cleanup()
  delete document.documentElement.dataset.palette
})

it('change les couleurs du site et retient le choix', () => {
  render(<ChoixPalette />)
  expect(screen.getByRole('radio', { name: /Charbon/ })).toBeChecked()

  fireEvent.click(screen.getByRole('radio', { name: /Jade/ }))

  expect(screen.getByRole('radio', { name: /Jade/ })).toBeChecked()
  expect(document.documentElement.dataset.palette).toBe('jade')
  expect(paletteEnregistree()).toBe('jade')
})

it('ignore une palette enregistrée qui n\'existe plus', () => {
  localStorage.setItem('clic-clap-palette', 'or')
  expect(paletteEnregistree()).toBe('charbon')
})
