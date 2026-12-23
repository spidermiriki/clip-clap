// Promo dégressive d'un pack (#43). Le backend refait ce calcul et fait foi (PackDiscount.java) :
// modifier les deux ensemble.

/** Pourcentage de réduction : 5 % dès 2 créneaux, 10 % dès 4. */
export function reductionPack(nbCreneaux) {
  if (nbCreneaux >= 4) return 10
  if (nbCreneaux >= 2) return 5
  return 0
}

/**
 * Montants d'un pack, en euros. Calcul en centimes entiers, car 0,1 + 0,2 ne vaut pas 0,3 en
 * JavaScript. La réduction est arrondie sur chaque créneau, comme dans le backend.
 */
export function totalPack(prixParCreneau, nbCreneaux) {
  const pourcentage = reductionPack(nbCreneaux)
  const prix = Math.round(prixParCreneau * 100)
  const prixReduit = Math.round((prix * (100 - pourcentage)) / 100)
  return {
    pourcentage,
    sousTotal: (prix * nbCreneaux) / 100,
    remise: ((prix - prixReduit) * nbCreneaux) / 100,
    total: (prixReduit * nbCreneaux) / 100,
  }
}
