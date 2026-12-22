# SP2PP — spécifications

Convertir le classeur Excel de suivi des produits structurés en fichier XML Portfolio Performance (PP), pour visualiser le portefeuille et son évolution dans le temps.

## 1. Objectifs

- Lister le portefeuille en cours (onglet 1).
- Lister les produits structurés utilisés (onglet 2).
- Analyser les risques : assureur, courtier, taux de rendement, bouquet, garant, émetteur, sous-jacents (indices), ancienneté (onglet 3).
- Lister les produits remboursés (onglet 4).
- Suivre l'évolution du portefeuille dans le temps : capital investi, valeur, rendement.

## 2. Décisions

| # | Décision | Statut |
|---|---|---|
| D1 | L'Excel est la seule source de vérité. Le fichier PP est régénéré en entier à chaque exécution et n'est pas modifié à la main. | Validé |
| D2 | Un portefeuille PP (avec son compte espèces) par contrat (courtier + assureur), et non plus par courtier seul. | Validé, réalisé |
| D3 | Une taxonomie PP par critère de risque : niveau de risque, assureur, courtier, garant, indice, rendement, ancienneté, bouquet (détail § 4). Pas de taxonomie émetteur : l'Excel ne donne que le garant. | Validé, réalisé |
| D4 | Attributs par produit, affichables en colonnes dans PP : coupon, barrière, date de constatation initiale, échéance. | Validé |
| D5 | Coupons des Phoenix : voir § 6. | À décider |
| D6 | Les produits actifs restent valorisés au nominal jusqu'au remboursement (pas d'estimation ni de cours d'émetteur). | Validé, hors périmètre |
| D7 | L'argent remboursé est réinvesti (« positions roulées ») : il finance les achats suivants du même contrat, un dépôt ne complète que la somme manquante. | Validé, réalisé |

## 3. Règles de conversion

- Nominal d'un produit : 1 000 € par part.
- Contrat : couple courtier + assureur, nommé « Courtier - Assureur ». Courtier et assureur sont obligatoires sur chaque ligne des onglets 1 et 4 (sinon arrêt, avec la cellule en cause).
- Achat : à la date de constatation initiale, pour nombre de parts × 1 000 €.
- Remboursement : vente à la date de remboursement, pour nombre de parts × 1 000 € + gain.
- Ordre : les opérations des onglets 1 et 4 sont triées par date ; le même jour, les ventes passent avant les achats.
- Dépôt (D7) : à chaque achat, si le solde du compte est insuffisant, un dépôt de la différence est ajouté à la même date. Le compte n'est jamais débiteur.
- Solde espèces final de chaque contrat affiché en fin de traitement, à comparer aux liquidités réelles.
- Cours du produit : un seul cours, au nominal, à la date de constatation initiale (D6).
- Listes de suivi PP : « Produits actifs » (onglet 1) et « Produits remboursés » (onglet 4).
- Formats PP : parts × 10^8, montants en centimes, cours × 10^8.
- Lignes ignorées avec avertissement : ISIN absent de l'onglet 2, ISIN en double dans l'onglet 2.

## 4. Taxonomies (D3)

| Taxonomie | Source | Catégories | Produits classés |
|---|---|---|---|
| Rémunération & risque | Onglet 1, K | Faible, Moyen, Fort | En cours |
| Ancienneté | Onglet 1, J | À venir, moins d'1 an, 1 à 2 ans, 2 à 3 ans, 3 ans et plus (au jour de l'exécution) | En cours |
| Assureur | Onglets 1 et 4, D | Une par assureur | En cours et remboursés |
| Courtier | Onglets 1 et 4, C | Un par courtier | En cours et remboursés |
| Garant | Onglet 2, L | Un par garant | En cours et remboursés |
| Indice | Onglet 2, J (à défaut K) | Un par code indice, ou par libellé sans code | En cours et remboursés |
| Rendement annuel brut | Onglet 2, D | Moins de 6 %, 6 à moins de 9 %, 9 à 12 %, plus de 12 % | En cours et remboursés |
| Bouquet | Onglet 2, C | Sans bouquet (0), puis une par valeur | En cours et remboursés |

- Critère vide ou en erreur (`#NUM!`) : catégorie « Non classé ».
- Produit réparti sur plusieurs catégories (ex. deux assureurs) : affectation en pourcentage, au prorata des parts. Les positions en cours priment sur les positions remboursées.
- Contrat (courtier + assureur) : pas de taxonomie, c'est le portefeuille PP (D2).
- Contrôle : les totaux des produits en cours doivent être égaux à ceux de l'onglet 3.

## 5. Lecture du classeur (état actuel)

Colonnes lues par position ; la ligne 1 est l'en-tête.

| Onglet | Colonne | Donnée |
|---|---|---|
| 1 Portefeuille | A | ISIN |
| | C | Courtier |
| | D | Assureur |
| | E | Nombre de parts |
| | J | Date de constatation initiale |
| | K | Niveau de risque (Faible, Moyen, Fort) |
| 2 Produits structurés | A | ISIN |
| | B | Nom |
| | C | Bouquet |
| | D | Rendement annuel brut (%) |
| | J, K | Code et libellé de l'indice de référence |
| | L | Garant de la formule (attribut `issuer`) |
| | M | Date initiale (date de constatation initiale) |
| 3 Risques | — | Non lu : synthèses de l'onglet 1, reproduites par les taxonomies (§ 4) |
| 4 PS remboursés | A | ISIN |
| | C | Courtier |
| | D | Assureur |
| | E | Nombre de parts |
| | J | Date de remboursement |
| | K | Gain (€) |

Colonnes disponibles et non lues à ce jour :
- onglet 1 : G garant, H indice (repris de l'onglet 2) ;
- onglet 2 : E autocall %, F airbag %, G airbag perf %, I constatation, N date finale, O lien (D4).

Jeu de test : `data/modele-anonymise.xlsx` (quantités et montants aléatoires, courtiers et assureurs fictifs). Points relevés dans le classeur :
- onglet 2 : ISIN `FR1459ABC462` en double (lignes 123 et 132), la 2e ligne est ignorée ;
- onglet 1 : 4 produits à date initiale future ont un risque `#NUM!` (« Non classé ») ;
- onglet 2 : 2 produits en cours sans code indice, absents du total « Indice » de l'onglet 3 ;
- onglet 4 : colonnes G « Garant » et H « Indice » décalées d'une colonne (RECHERCHEV), non lues par SP2PP.

## 6. Point ouvert : coupons des Phoenix (D5)

| | A. Gain au remboursement (actuel) | B. Coupons à leur date de versement |
|---|---|---|
| Principe | Tout le gain est constaté à la vente | Chaque coupon versé est un revenu (dividende) sur le compte du contrat ; la vente se fait au nominal |
| Courbe dans le temps | Progression par marches, au remboursement | Progression au fil des versements, plus fidèle |
| Revenus dans PP | Aucun | Vue « Revenus » par mois / année exploitable |
| Données nécessaires | Gain total (déjà présent) | Date et montant de chaque coupon versé, coupons mémoire compris |
| Effort | Aucun | Un onglet ou des colonnes de versements à tenir dans l'Excel |

Critère de choix : B n'a d'intérêt que si l'Excel garde l'historique des versements (ou peut le garder sans effort). Sinon, rester sur A.
Option intermédiaire : B pour les Phoenix uniquement, A pour les Autocall / Athena (coupon payé au rappel).

## 7. Limites connues

- Dépôts déduits et non réels : l'Excel ne contient ni versements, ni retraits, ni intérêts du fonds euros, ni frais. Le solde calculé peut donc s'écarter des liquidités réelles. Évolution possible : un onglet « Versements » (date, contrat, montant) lu à la place des dépôts déduits.
- Un achat est enregistré dès que le produit figure dans l'onglet 1, même si sa date initiale est future.
- Les attributs `issuer` et `strike date` sont écrits sans leur définition dans les réglages PP : affichage en colonnes à traiter avec D4.
- Ouverture du fichier produit dans PP : à valider.

## 8. Hors périmètre

- Valorisation des produits actifs (D6).
- Import automatique des cours.
- Modification du fichier PP à la main (D1).

## 9. Technique

- Java 8, Maven, Apache POI (lecture Excel), XStream (écriture XML).
- Usage : `SP2PP <fichier.xlsx> [sortie.xml]` (sortie par défaut `output.xml`).
- Portfolio Performance : Java 21 minimum, JRE embarqué ; le XML produit déclare la version de format 68, mise à jour par PP à l'ouverture.
