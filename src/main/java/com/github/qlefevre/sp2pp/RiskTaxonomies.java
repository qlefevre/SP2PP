package com.github.qlefevre.sp2pp;

import java.awt.Color;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;

import com.github.qlefevre.sp2pp.model.Classification;
import com.github.qlefevre.sp2pp.model.Client;
import com.github.qlefevre.sp2pp.model.Security;
import com.github.qlefevre.sp2pp.model.Taxonomy;
import com.github.qlefevre.sp2pp.settings.Config;
import com.github.qlefevre.sp2pp.settings.ConfigEntry;
import com.github.qlefevre.sp2pp.settings.ConfigSet;
import com.github.qlefevre.sp2pp.settings.Configurations;

/**
 * Crée une taxonomie Portfolio Performance par critère de risque : niveau de risque, assureur, courtier, garant, indice,
 * rendement, ancienneté et bouquet.
 * <p>
 * Une taxonomie classe des titres, pas des lignes de portefeuille. Un produit réparti sur plusieurs catégories (par
 * exemple détenu chez deux courtiers) y est donc affecté en pourcentage, au prorata des montants.
 */
final class RiskTaxonomies {

    /** Colonnes de l'onglet 2 (index à partir de 0) : C bouquet, D rendement annuel brut, J code indice, K indice, L garant. */
    private static final int COL_BUNDLE = 2;
    private static final int COL_YIELD = 3;
    private static final int COL_INDEX_CODE = 9;
    private static final int COL_INDEX_NAME = 10;
    private static final int COL_GUARANTOR = 11;

    /** Catégorie des produits dont le critère est vide ou en erreur dans l'Excel (#NUM!). */
    private static final String UNCLASSIFIED = "Non classé";

    private static final String NO_BUNDLE = "Sans bouquet";
    private static final String BUNDLE_PREFIX = "Bouquet ";

    /** Tranches de rendement annuel brut, dans l'ordre d'affichage. */
    private static final String YIELD_UNDER_6 = "Moins de 6 %";
    private static final String YIELD_6_TO_9 = "De 6 à moins de 9 %";
    private static final String YIELD_9_TO_12 = "De 9 à 12 %";
    private static final String YIELD_OVER_12 = "Plus de 12 %";

    /** Tranches d'ancienneté, dans l'ordre d'affichage. */
    private static final String AGE_FUTURE = "À venir";
    private static final String AGE_UNDER_1 = "Moins d'1 an";
    private static final String AGE_1_TO_2 = "De 1 à 2 ans";
    private static final String AGE_2_TO_3 = "De 2 à 3 ans";
    private static final String AGE_OVER_3 = "3 ans et plus";

    /** Position d'un produit sur un contrat : une ligne de l'onglet 1 (active) ou de l'onglet 4 (remboursée). */
    static final class Holding {
        private final boolean active;
        private final Security security;
        private final String broker;
        private final String insurer;
        private final BigDecimal shares;
        /** Niveau de risque et date initiale : connus seulement pour les produits actifs, sinon null. */
        private final String risk;
        private final LocalDate startDate;

        Holding(boolean active, Security security, String broker, String insurer, BigDecimal shares, String risk,
                LocalDate startDate) {
            this.active = active;
            this.security = security;
            this.broker = broker;
            this.insurer = insurer;
            this.shares = shares;
            this.risk = risk;
            this.startDate = startDate;
        }
    }

    private final Client client;
    private final List<Holding> holdings;
    /** Ligne de l'onglet 2 de chaque ISIN (la première en cas de doublon, comme pour les titres). */
    private final Map<String, Row> products = new HashMap<>();
    private final Configurations views = new Configurations();
    private final String allPortfoliosFilter;

    private RiskTaxonomies(Client client, Sheet productsSheet, List<Holding> holdings, String allPortfoliosFilter) {
        this.client = client;
        this.holdings = holdings;
        this.allPortfoliosFilter = allPortfoliosFilter;
        for (Row row : productsSheet) {
            products.putIfAbsent(ExcelCells.getString(row, 0), row);
        }
    }

    /**
     * Ajoute toutes les taxonomies au fichier.
     *
     * @param allPortfoliosFilter identifiant du filtre regroupant tous les portefeuilles, présélectionné dans les vues
     * @param today date de calcul de l'ancienneté
     */
    static void addAll(Client client, Sheet productsSheet, List<Holding> holdings, String allPortfoliosFilter,
            LocalDate today) {
        new RiskTaxonomies(client, productsSheet, holdings, allPortfoliosFilter).addAll(today);
    }

    private void addAll(LocalDate today) {
        // Couleurs reprises de l'Excel pour les niveaux de risque
        Map<String, String> riskColors = new LinkedHashMap<>();
        riskColors.put("Faible", "#b6d7a8");
        riskColors.put("Moyen", "#b7e1cd");
        riskColors.put("Fort", "#fff2cc");

        List<String> noOrder = Collections.emptyList();

        // Critères propres aux produits en cours : l'onglet 4 ne donne pas le risque, et l'âge n'a plus de sens
        add("Rémunération & risque", true, holding -> holding.risk, Arrays.asList("Faible", "Moyen", "Fort"),
                riskColors);
        add("Ancienneté", true, holding -> ageBand(holding.startDate, today),
                Arrays.asList(AGE_FUTURE, AGE_UNDER_1, AGE_1_TO_2, AGE_2_TO_3, AGE_OVER_3), null);

        // Les produits remboursés sont aussi classés : la répartition reste lisible à une date passée
        add("Assureur", false, holding -> holding.insurer, noOrder, null);
        add("Courtier", false, holding -> holding.broker, noOrder, null);
        add("Garant", false, holding -> productText(holding, COL_GUARANTOR), noOrder, null);
        add("Indice", false, this::indexName, noOrder, null);
        add("Rendement annuel brut", false, this::yieldBand,
                Arrays.asList(YIELD_UNDER_6, YIELD_6_TO_9, YIELD_9_TO_12, YIELD_OVER_12), null);
        add("Bouquet", false, this::bundleName, bundleOrder(), null);

        ConfigEntry entry = new ConfigEntry();
        entry.setString("client-filter-selection");
        ConfigSet configSet = new ConfigSet();
        configSet.setConfigurations(views);
        entry.setConfigSet(configSet);
        client.getSettings().getConfigurationSets().getEntry().add(entry);
    }

    /**
     * Crée une taxonomie à partir d'un critère.
     *
     * @param criterion catégorie d'une position ; vide ou null = « Non classé »
     * @param order catégories à afficher en premier, dans cet ordre ; les autres suivent par ordre alphabétique
     * @param colors couleurs imposées par catégorie, ou null
     */
    private void add(String title, boolean activeOnly, Function<Holding, String> criterion, List<String> order,
            Map<String, String> colors) {
        // Parts par titre puis par catégorie
        Map<Security, Map<String, BigDecimal>> split = new LinkedHashMap<>();
        for (Holding holding : holdings) {
            // Un produit encore détenu est réparti selon ses seules positions actives, pour coller à l'onglet 3
            if (!holding.active && (activeOnly || isActive(holding.security))) {
                continue;
            }
            String category = criterion.apply(holding);
            split.computeIfAbsent(holding.security, s -> new TreeMap<>())
                    .merge(category == null || category.isEmpty() ? UNCLASSIFIED : category, holding.shares,
                            BigDecimal::add);
        }

        Map<String, Integer> ranks = new HashMap<>();
        order.forEach(category -> ranks.put(category, ranks.size()));
        ranks.put(UNCLASSIFIED, Integer.MAX_VALUE);
        Map<String, Classification> categories = new TreeMap<>((a, b) -> {
            int byRank = Integer.compare(ranks.getOrDefault(a, order.size()), ranks.getOrDefault(b, order.size()));
            return byRank != 0 ? byRank : a.compareTo(b);
        });

        Taxonomy taxonomy = new Taxonomy(title);
        Classification root = new Classification(null, UUID.randomUUID().toString(), title, "#AAAAAA");
        taxonomy.setRootNode(root);
        split.forEach((security, byCategory) -> assign(root, categories, security, byCategory));

        int position = 0;
        for (Classification category : categories.values()) {
            String color = colors == null ? null : colors.get(category.getName());
            category.setColor(color != null ? color : color(category.getName(), position));
            category.setRank(position++);
            root.addChild(category);
        }
        client.getTaxonomies().add(taxonomy);

        // Vue de la taxonomie filtrée sur l'ensemble des portefeuilles
        Config view = new Config();
        view.setUuid("TaxonomyView-" + taxonomy.getId());
        view.setName("");
        view.setData(allPortfoliosFilter);
        views.getConfig().add(view);
    }

    /** Affecte un titre à ses catégories au prorata des parts ; la dernière reçoit le reste, pour un total de 100 %. */
    private static void assign(Classification root, Map<String, Classification> categories, Security security,
            Map<String, BigDecimal> byCategory) {
        BigDecimal total = byCategory.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        int remainingWeight = Classification.ONE_HUNDRED_PERCENT;
        int remainingCategories = byCategory.size();
        for (Map.Entry<String, BigDecimal> part : byCategory.entrySet()) {
            remainingCategories--;
            int weight = remainingWeight;
            if (remainingCategories > 0) {
                weight = total.signum() == 0 ? 0
                        : part.getValue().multiply(BigDecimal.valueOf(Classification.ONE_HUNDRED_PERCENT))
                                .divide(total, 0, RoundingMode.DOWN).intValueExact();
            }
            remainingWeight -= weight;
            categories.computeIfAbsent(part.getKey(),
                    name -> new Classification(root, UUID.randomUUID().toString(), name, "#CCCCCC"))
                    .addAssignment(new Classification.Assignment(security, weight));
        }
    }

    private boolean isActive(Security security) {
        return holdings.stream().anyMatch(holding -> holding.active && holding.security == security);
    }

    /** Couleur stable d'une exécution à l'autre ; le nombre d'or espace les teintes des catégories voisines. */
    private static String color(String category, int position) {
        if (UNCLASSIFIED.equals(category)) {
            return "#cccccc";
        }
        int rgb = Color.HSBtoRGB((float) (position * 0.618034 % 1), 0.45f, 0.85f);
        return String.format("#%06x", rgb & 0xFFFFFF);
    }

    private String productText(Holding holding, int column) {
        return ExcelCells.getString(products.get(holding.security.getIsin()), column);
    }

    /** Code de l'indice, ou son libellé s'il n'a pas de code (ex. un taux CMS). */
    private String indexName(Holding holding) {
        String code = productText(holding, COL_INDEX_CODE);
        return code.isEmpty() ? productText(holding, COL_INDEX_NAME) : code;
    }

    private String bundleName(Holding holding) {
        if (productText(holding, COL_BUNDLE).isEmpty()) {
            return null;
        }
        BigDecimal bundle = ExcelCells.getNumber(products.get(holding.security.getIsin()), COL_BUNDLE);
        return bundle.signum() == 0 ? NO_BUNDLE : BUNDLE_PREFIX + bundle.stripTrailingZeros().toPlainString();
    }

    /** « Sans bouquet », puis les bouquets par valeur : l'ordre alphabétique placerait 4 après 34. */
    private List<String> bundleOrder() {
        List<String> order = holdings.stream().map(this::bundleName)
                .filter(name -> name != null && name.startsWith(BUNDLE_PREFIX)).distinct()
                .sorted(Comparator.comparing(name -> new BigDecimal(name.substring(BUNDLE_PREFIX.length()))))
                .collect(Collectors.toList());
        order.add(0, NO_BUNDLE);
        return order;
    }

    private String yieldBand(Holding holding) {
        if (productText(holding, COL_YIELD).isEmpty()) {
            return null;
        }
        double yield = ExcelCells.getNumber(products.get(holding.security.getIsin()), COL_YIELD).doubleValue();
        if (yield < 6) {
            return YIELD_UNDER_6;
        } else if (yield < 9) {
            return YIELD_6_TO_9;
        } else if (yield <= 12) {
            return YIELD_9_TO_12;
        }
        return YIELD_OVER_12;
    }

    private static String ageBand(LocalDate startDate, LocalDate today) {
        if (startDate.isAfter(today)) {
            return AGE_FUTURE;
        }
        long years = ChronoUnit.YEARS.between(startDate, today);
        if (years < 1) {
            return AGE_UNDER_1;
        } else if (years < 2) {
            return AGE_1_TO_2;
        } else if (years < 3) {
            return AGE_2_TO_3;
        }
        return AGE_OVER_3;
    }

}
