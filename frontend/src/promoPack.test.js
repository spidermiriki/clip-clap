import { describe, expect, it } from 'vitest'
import { reductionPack, totalPack } from './promoPack'

describe('Promo dégressive d\'un pack (#43)', () => {
  it.each([[0, 0], [1, 0], [2, 5], [3, 5], [4, 10], [7, 10]])('%i créneau(x) : %i %%', (nb, attendu) => {
    expect(reductionPack(nb)).toBe(attendu)
  })

  // Mêmes prix que PackDiscountTest.java : l'écran et le backend doivent donner le même montant
  it.each([[120, 1, 120], [120, 2, 114], [120, 4, 108], [33.33, 2, 31.66], [5.05, 2, 4.8]])(
    '%d € dans un pack de %i : %d € par créneau', (prix, nb, prixReduit) => {
      expect(totalPack(prix, nb).total).toBeCloseTo(prixReduit * nb, 5)
    })

  it('détaille le sous-total, la remise et le total', () => {
    expect(totalPack(120, 4)).toEqual({ pourcentage: 10, sousTotal: 480, remise: 48, total: 432 })
  })
})
