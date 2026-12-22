# SP2PP

**Structured Product Excel to Portfolio Performance**

SP2PP convertit un classeur Excel de suivi de produits structurés en fichier XML pour [Portfolio Performance](https://www.portfolio-performance.info/), afin de visualiser le portefeuille et son évolution dans le temps.

L'Excel reste la seule source : le fichier XML est régénéré en entier à chaque exécution et ne doit pas être modifié à la main.

## Ce que contient le fichier produit

- **Titres** : tous les produits structurés, avec leur ISIN, leur garant et leur date initiale.
- **Un portefeuille et un compte espèces par contrat** (courtier + assureur).
- **Achats et remboursements**, triés par date. L'argent remboursé finance les achats suivants du même contrat ; un dépôt n'est ajouté que pour la somme manquante.
- **Deux listes de suivi** : produits actifs et produits remboursés.
- **Huit taxonomies** : niveau de risque, ancienneté, assureur, courtier, garant, indice, rendement et bouquet.

## Prérequis

- Java 8 ou plus (JDK)
- Maven 3
- Portfolio Performance, pour ouvrir le résultat

## Utilisation

Depuis le dossier du projet, avec le classeur d'exemple :

```
mvn compile exec:java "-Dexec.mainClass=com.github.qlefevre.sp2pp.SP2PP" "-Dexec.args=data/modele-anonymise.xlsx output.xml"
```

- 1er argument : le classeur Excel (`.xlsx`), obligatoire.
- 2e argument : le fichier produit, facultatif (`output.xml` par défaut). Un fichier existant est remplacé.

Ouvrir ensuite le fichier XML dans Portfolio Performance.

En fin de traitement, SP2PP affiche le solde espèces calculé pour chaque contrat, à comparer aux liquidités réelles.

## Format du classeur

Les onglets et les colonnes sont lus **par position** ; la première ligne de chaque onglet est l'en-tête.

| Onglet | Contenu | Colonnes lues |
|---|---|---|
| 1 | Portefeuille en cours | A ISIN, C courtier, D assureur, E quantité, J date initiale, K risque |
| 2 | Produits structurés | A ISIN, B nom, C bouquet, D rendement annuel brut, J code indice, K indice, L garant, M date initiale |
| 3 | Risques | Non lu : ses répartitions sont recalculées dans les taxonomies |
| 4 | Produits remboursés | A ISIN, C courtier, D assureur, E quantité, J date de remboursement, K gain |

Une part vaut 1 000 € de nominal. Chaque ISIN des onglets 1 et 4 doit figurer dans l'onglet 2.

[data/modele-anonymise.xlsx](data/modele-anonymise.xlsx) sert de modèle : quantités et montants aléatoires, courtiers et assureurs fictifs.

## Messages

| Message | Signification |
|---|---|
| `ISIN en double ignoré` | Le produit figure deux fois dans l'onglet 2 ; seule la première ligne est lue |
| `ISIN absent de l'onglet des produits, ligne ignorée` | Ajouter le produit dans l'onglet 2 |
| `courtier obligatoire`, `assureur obligatoire`, `date attendue`, `nombre attendu` | Arrêt : corriger la cellule indiquée |
| `Log4j2 could not find a logging implementation` | Sans effet sur le résultat |

## Limites

- Les dépôts sont déduits : le classeur ne contient ni versements, ni retraits, ni intérêts, ni frais. Les soldes peuvent donc s'écarter de la réalité.
- Les produits en cours sont valorisés au nominal jusqu'à leur remboursement.
- Le gain est constaté en une fois au remboursement ; les coupons intermédiaires ne sont pas gérés.
- Il n'y a pas encore de tests automatisés.

## Organisation du code

| Élément | Rôle |
|---|---|
| `SP2PP` | Programme principal : lecture des onglets, achats, remboursements et dépôts |
| `RiskTaxonomies` | Taxonomies par critère de risque |
| `ExcelCells` | Lecture des cellules Excel |
| `XmlGenerator`, `xstream` | Écriture du XML |
| `model`, `settings` | Structure du fichier Portfolio Performance |

Les règles détaillées et les décisions sont dans [SPECS.md](SPECS.md).

## Confidentialité

Ne pas publier de classeur réel ni le fichier XML qui en est issu. `.gitignore` exclut tous les classeurs Excel, sauf `data/modele-anonymise.xlsx`, ainsi que `output.xml` et `output.*.xml`. Un fichier de sortie nommé autrement n'est pas exclu.

## Licence

Apache 2.0, voir [LICENSE](LICENSE).
