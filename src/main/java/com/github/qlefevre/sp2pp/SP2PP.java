package com.github.qlefevre.sp2pp;

import java.io.FileInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.github.qlefevre.sp2pp.model.Account;
import com.github.qlefevre.sp2pp.model.AccountTransaction;
import com.github.qlefevre.sp2pp.model.BuySellEntry;
import com.github.qlefevre.sp2pp.model.Client;
import com.github.qlefevre.sp2pp.model.Portfolio;
import com.github.qlefevre.sp2pp.model.PortfolioTransaction;
import com.github.qlefevre.sp2pp.model.Security;
import com.github.qlefevre.sp2pp.model.Taxonomy;
import com.github.qlefevre.sp2pp.model.Watchlist;
import com.github.qlefevre.sp2pp.settings.AttributeTypes;
import com.github.qlefevre.sp2pp.settings.Bookmarks;
import com.github.qlefevre.sp2pp.settings.Config;
import com.github.qlefevre.sp2pp.settings.ConfigEntry;
import com.github.qlefevre.sp2pp.settings.ConfigSet;
import com.github.qlefevre.sp2pp.settings.ConfigurationSets;
import com.github.qlefevre.sp2pp.settings.Configurations;
import com.github.qlefevre.sp2pp.settings.Settings;

/**
 * Convertit le classeur Excel de suivi des produits structurés en fichier XML Portfolio Performance.
 * <p>
 * Les onglets 1 (en cours), 2 (produits) et 4 (remboursés) sont lus, puis le fichier est régénéré en entier à chaque
 * exécution. Les règles sont décrites dans SPECS.md.
 */
public class SP2PP {

    /** Onglets du classeur (index à partir de 0). */
    private static final int SHEET_PORTFOLIO = 0;
    private static final int SHEET_PRODUCTS = 1;
    private static final int SHEET_REDEEMED = 3;

    /** Colonnes de l'onglet 2 « Produits structurés » (index à partir de 0) : B nom, L garant de la formule, M date initiale. */
    private static final int PRODUCTS_COL_NAME = 1;
    private static final int PRODUCTS_COL_ISSUER = 11;
    private static final int PRODUCTS_COL_STRIKE_DATE = 12;

    /** Colonnes communes aux onglets 1 et 4 (index à partir de 0) : C courtier, D assureur. */
    private static final int COL_BROKER = 2;
    private static final int COL_INSURER = 3;

    /** Nominal standard d'un produit structuré, en euros. */
    private static final BigDecimal NOMINAL = BigDecimal.valueOf(1000);
    /** Portfolio Performance stocke les parts multipliées par 10^8. */
    private static final BigDecimal SHARES_FACTOR = BigDecimal.valueOf(100_000_000L);
    /** Portfolio Performance stocke les montants en centimes. */
    private static final BigDecimal AMOUNT_FACTOR = BigDecimal.valueOf(100);

    private static final String CURRENCY = "EUR";
    private static final String DEFAULT_OUTPUT = "output.xml";

    public static void main(String[] args) {
        if (args.length < 1) {
            System.err.println("Usage : SP2PP <fichier.xlsx> [sortie.xml]");
            System.exit(1);
        }
        String output = args.length > 1 ? args[1] : DEFAULT_OUTPUT;

        try (FileInputStream excelFile = new FileInputStream(args[0]);
                Workbook workbook = new XSSFWorkbook(excelFile)) {

            Client client = new Client("1");
            Map<String, Portfolio> portfoliosMap = new TreeMap<>();

            Map<String, Security> securitiesMap = addSecurities(workbook.getSheetAt(SHEET_PRODUCTS), client);

            // Les deux onglets sont lus en entier avant tout enregistrement : un achat de l'onglet 1 peut être payé
            // par un remboursement de l'onglet 4, il faut donc connaître toutes les opérations pour les trier par date
            List<Trade> trades = new ArrayList<>();
            List<RiskTaxonomies.Holding> holdings = new ArrayList<>();
            readActiveProducts(workbook.getSheetAt(SHEET_PORTFOLIO), client, securitiesMap, portfoliosMap, trades,
                    holdings);
            readRedeemedProducts(workbook.getSheetAt(SHEET_REDEEMED), client, securitiesMap, portfoliosMap, trades,
                    holdings);
            Map<String, Long> balances = recordTrades(trades);
            printBalances(balances);

            // Les réglages référencent les portefeuilles : ils sont créés une fois tous les contrats connus
            client.setSettings(createSettings(portfoliosMap));
            String allPortfoliosFilter = client.getSettings().getConfigurationSets().getEntry().get(0).getConfigSet()
                    .getConfigurations().getConfig().get(0).getUuid();
            RiskTaxonomies.addAll(client, workbook.getSheetAt(SHEET_PRODUCTS), holdings, allPortfoliosFilter,
                    LocalDate.now());
            // La configuration de l'affichage des colonnes du tableau des produits structurés est indépendante des portefeuilles
            addSecuritiesTableConfiguration(client);

            XmlGenerator.generateXml(client, output);
            System.out.println("Fichier XML créé : " + output);
        } catch (Exception e) {
            throw new RuntimeException("Erreur lors du traitement du fichier Excel : " + e.getMessage(), e);
        }
    }

    /**
     * Portefeuille (et son compte espèces) du contrat de la ligne, créé à la première rencontre. Un contrat est un
     * couple courtier + assureur : l'argent d'un contrat ne peut pas payer un achat sur un autre.
     */
    private static Portfolio getPortfolio(Client client, Map<String, Portfolio> portfoliosMap, Row row) {
        String contract = readRequired(row, COL_BROKER, "courtier") + " - "
                + readRequired(row, COL_INSURER, "assureur");
        return portfoliosMap.computeIfAbsent(contract, name -> {
            Account account = new Account(name, name);
            Portfolio portfolio = new Portfolio(name, name);
            portfolio.setReferenceAccount(account);
            client.addAccount(account);
            client.addPortfolio(portfolio);
            return portfolio;
        });
    }

    private static Map<String, Security> addSecurities(Sheet sheet, Client client) {
        Map<String, Security> securitiesMap = new LinkedHashMap<>();

        for (Row row : sheet) {
            String isin = readIsin(row);
            if (isin == null) {
                continue;
            }
            if (securitiesMap.containsKey(isin)) {
                // L'ISIN sert d'identifiant de référence dans le XML : un doublon casserait le fichier
                System.err.println("ISIN en double ignoré (" + ExcelCells.location(row, 0) + ") : " + isin);
                continue;
            }

            String name = ExcelCells.getString(row, PRODUCTS_COL_NAME);
            String issuer = ExcelCells.getString(row, PRODUCTS_COL_ISSUER);
            // Date de constatation initiale (strike date)
            LocalDate strikeDate = ExcelCells.getDate(row, PRODUCTS_COL_STRIKE_DATE);

            Security security = new Security(isin, name, isin, issuer, strikeDate.toString());
            client.addSecurity(security);
            securitiesMap.put(isin, security);
        }
        return securitiesMap;
    }

    /** Onglet 1 : un achat par produit en cours, à sa date de constatation initiale. */
    private static void readActiveProducts(Sheet sheet, Client client, Map<String, Security> securitiesMap,
            Map<String, Portfolio> portfoliosMap, List<Trade> trades, List<RiskTaxonomies.Holding> holdings) {

        Watchlist watchlist = new Watchlist("Produits actifs");
        client.addWatchlist(watchlist);

        for (Row row : sheet) {
            Security security = readSecurity(row, securitiesMap);
            if (security == null) {
                continue;
            }
            Portfolio portfolio = getPortfolio(client, portfoliosMap, row);
            BigDecimal shares = ExcelCells.getNumber(row, 4);
            // Date de constatation initiale
            LocalDate buyDate = ExcelCells.getDate(row, 9);

            trades.add(Trade.buy(portfolio, security, shares, buyDate));
            holdings.add(new RiskTaxonomies.Holding(true, security, ExcelCells.getString(row, COL_BROKER),
                    ExcelCells.getString(row, COL_INSURER), shares, ExcelCells.getString(row, 10), buyDate));
            watchlist.addSecurity(security);
        }
    }

    /** Onglet 4 : un achat puis une vente par produit remboursé. */
    private static void readRedeemedProducts(Sheet sheet, Client client, Map<String, Security> securitiesMap,
            Map<String, Portfolio> portfoliosMap, List<Trade> trades, List<RiskTaxonomies.Holding> holdings) {

        Watchlist watchlist = new Watchlist("Produits remboursés");
        client.addWatchlist(watchlist);

        for (Row row : sheet) {
            Security security = readSecurity(row, securitiesMap);
            if (security == null) {
                continue;
            }
            Portfolio portfolio = getPortfolio(client, portfoliosMap, row);
            BigDecimal shares = ExcelCells.getNumber(row, 4);

            // L'onglet 4 ne donne pas la date d'achat : on prend la date de constatation initiale de l'onglet 2
            LocalDate buyDate = LocalDate.parse(security.getAttributes().get("strike date"));
            trades.add(Trade.buy(portfolio, security, shares, buyDate));

            // Vente à la date de remboursement : nominal + gain
            BigDecimal gain = ExcelCells.getNumber(row, 10);
            LocalDate sellDate = ExcelCells.getDate(row, 9);
            trades.add(Trade.sell(portfolio, security, shares, gain, sellDate));
            holdings.add(new RiskTaxonomies.Holding(false, security, ExcelCells.getString(row, COL_BROKER),
                    ExcelCells.getString(row, COL_INSURER), shares, null, null));

            watchlist.addSecurity(security);
        }
    }

    /**
     * Enregistre les opérations dans l'ordre chronologique en faisant « rouler » l'argent : un remboursement reste sur
     * le compte du contrat et finance les achats suivants. Un dépôt n'est ajouté que pour la somme manquante au moment
     * d'un achat ; le compte n'est donc jamais débiteur.
     * <p>
     * Les dépôts sont déduits, l'Excel ne contenant ni les versements, ni les retraits, ni les intérêts, ni les frais.
     *
     * @return solde espèces final de chaque contrat, en centimes
     */
    private static Map<String, Long> recordTrades(List<Trade> trades) {
        // Le même jour, les ventes passent avant les achats pour que l'argent remboursé soit disponible
        trades.sort(Comparator.comparing((Trade trade) -> trade.date).thenComparing(trade -> trade.isBuy));

        Map<String, Long> balances = new TreeMap<>();
        for (Trade trade : trades) {
            Account account = trade.portfolio.getReferenceAccount();
            long balance = balances.getOrDefault(account.getName(), 0L);

            if (trade.isBuy) {
                long missing = trade.amount - balance;
                if (missing > 0) {
                    account.addTransaction(new AccountTransaction(trade.date, CURRENCY, missing, null,
                            AccountTransaction.Type.DEPOSIT));
                    balance += missing;
                }
                recordTrade(trade.portfolio, trade.security, trade.shares, trade.amount, trade.date,
                        PortfolioTransaction.Type.BUY, AccountTransaction.Type.BUY);
                balance -= trade.amount;
            } else {
                recordTrade(trade.portfolio, trade.security, trade.shares, trade.amount, trade.date,
                        PortfolioTransaction.Type.SELL, AccountTransaction.Type.SELL);
                balance += trade.amount;
            }
            balances.put(account.getName(), balance);
        }
        return balances;
    }

    /** Affiche le solde espèces final de chaque contrat, à comparer aux liquidités réelles. */
    private static void printBalances(Map<String, Long> balances) {
        System.out.println("Solde espèces calculé par contrat :");
        balances.forEach((contract, balance) -> System.out.println(
                "  " + contract + " : " + BigDecimal.valueOf(balance, 2).toPlainString() + " " + CURRENCY));
    }

    /** Enregistre une opération des deux côtés (portefeuille et compte) et relie les deux écritures. */
    private static void recordTrade(Portfolio portfolio, Security security, long shares, long amount, LocalDate date,
            PortfolioTransaction.Type portfolioType, AccountTransaction.Type accountType) {
        Account account = portfolio.getReferenceAccount();
        PortfolioTransaction transaction = new PortfolioTransaction(date, CURRENCY, amount, security, shares,
                portfolioType);
        portfolio.addTransaction(transaction);
        AccountTransaction accountTransaction = new AccountTransaction(date, CURRENCY, amount, security, accountType);
        account.addTransaction(accountTransaction);
        new BuySellEntry(portfolio, transaction, account, accountTransaction);
    }

    /** ISIN de la ligne, ou null pour la ligne d'en-tête et les lignes vides. */
    private static String readIsin(Row row) {
        if (row.getRowNum() == 0) {
            return null;
        }
        String isin = ExcelCells.getString(row, 0);
        return isin.isEmpty() ? null : isin;
    }

    /** Titre de la ligne, ou null si la ligne est vide ou si l'ISIN est absent de l'onglet des produits. */
    private static Security readSecurity(Row row, Map<String, Security> securitiesMap) {
        String isin = readIsin(row);
        if (isin == null) {
            return null;
        }
        Security security = securitiesMap.get(isin);
        if (security == null) {
            System.err.println("ISIN absent de l'onglet des produits, ligne ignorée (" + ExcelCells.location(row, 0)
                    + ") : " + isin);
        }
        return security;
    }

    /** Texte d'une cellule obligatoire ; l'erreur indique l'onglet et la cellule en cause. */
    private static String readRequired(Row row, int column, String label) {
        String value = ExcelCells.getString(row, column);
        if (value.isEmpty()) {
            throw new IllegalArgumentException(ExcelCells.location(row, column) + " : " + label + " obligatoire");
        }
        return value;
    }

    private static long toShares(BigDecimal shares) {
        return shares.multiply(SHARES_FACTOR).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static long toAmount(BigDecimal euros) {
        return euros.multiply(AMOUNT_FACTOR).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static Settings createSettings(Map<String, Portfolio> portfoliosMap) {
        Settings settings = new Settings();

        // Empty bookmarks
        settings.setBookmarks(new Bookmarks());

        // Empty attributeTypes
        settings.setAttributeTypes(new AttributeTypes());

        // ConfigurationSets with one entry
        ConfigurationSets configSets = new ConfigurationSets();

        // Filtre regroupant tous les portefeuilles
        ConfigEntry entry = new ConfigEntry();
        entry.setString("client-filter-definitions");
        ConfigSet configSet = new ConfigSet();
        Configurations configurations = new Configurations();
        Config portfolioConfig = new Config();
        portfolioConfig.setUuid(UUID.randomUUID().toString());
        portfolioConfig.setName("Tous");
        portfolioConfig.setData(portfoliosMap.values().stream().map(Portfolio::getUuid).map(Object::toString)
                .collect(Collectors.joining(",")));
        configurations.getConfig().add(portfolioConfig);
        configSet.setConfigurations(configurations);
        entry.setConfigSet(configSet);

        configSets.getEntry().add(entry);

        // Ajout des périodes de reporting pour les graphiques et les statistiques (L1Y0 = 1 an, L2Y0 = 2 ans, etc.)
        ConfigEntry reportingPeriodsEntry = new ConfigEntry();
        reportingPeriodsEntry.setString("reporting-periods");
        ConfigSet reportingPeriodsSet = new ConfigSet();
        Configurations reportingPeriods = new Configurations();
        for (String period : new String[] { "L1Y0", "L2Y0", "L3Y0", "L5Y0", "L10Y0", "L15Y0", "L20Y0"}) {
            reportingPeriods.getConfig().add(new Config("", "", period));
        }
        reportingPeriodsSet.setConfigurations(reportingPeriods);
        reportingPeriodsEntry.setConfigSet(reportingPeriodsSet);
        configSets.getEntry().add(reportingPeriodsEntry);

        settings.setConfigurationSets(configSets);

        return settings;
    }

    /**
     * Ajoute la configuration de l'affichage des colonnes du tableau des produits structurés.
     * @param client
     */
    private static void addSecuritiesTableConfiguration(Client client) {
        Map<String, String> taxonomyIds = client.getTaxonomies().stream()
                .collect(Collectors.toMap(Taxonomy::getName, Taxonomy::getId));
        String bouquetId = requiredTaxonomyId(taxonomyIds, "Bouquet");
        String yieldId = requiredTaxonomyId(taxonomyIds, "Rendement annuel brut");
        String indexId = requiredTaxonomyId(taxonomyIds, "Indice");
        String guarantorId = requiredTaxonomyId(taxonomyIds, "Garant");
        String data = "{\"items\":[{\"id\":\"1\",\"width\":141},{\"id\":\"0\",\"width\":187},"
                + "{\"id\":\"" + bouquetId + "\",\"label\":\"Bouquet\",\"option\":\"1\",\"width\":120},"
                + "{\"id\":\"" + yieldId + "\",\"label\":\"Rendement\",\"option\":\"1\",\"width\":166},"
                + "{\"id\":\"" + indexId + "\",\"label\":\"Indice\",\"option\":\"1\",\"width\":120},"
                + "{\"id\":\"" + guarantorId + "\",\"label\":\"Garant\",\"option\":\"1\",\"width\":156}]}";

        ConfigEntry entry = new ConfigEntry();
        entry.setString("name.abuchen.portfolio.ui.views.SecuritiesTable");
        ConfigSet configSet = new ConfigSet();
        Configurations configurations = new Configurations();
        configurations.getConfig().add(new Config(UUID.randomUUID().toString(), "Standard", data));
        configSet.setConfigurations(configurations);
        entry.setConfigSet(configSet);
        client.getSettings().getConfigurationSets().getEntry().add(entry);
    }

    /**
     * Renvoie l'identifiant de la taxonomie nommée, ou lève une exception si elle est absente.
     * @param taxonomyIds
     * @param name
     * @return
     */
    private static String requiredTaxonomyId(Map<String, String> taxonomyIds, String name) {
        String id = taxonomyIds.get(name);
        if (id == null) {
            throw new IllegalStateException("Taxonomie manquante pour la colonne SecuritiesTable : " + name);
        }
        return id;
    }

    /** Achat ou vente lu dans l'Excel, en attente d'enregistrement (voir {@link #recordTrades(List)}). */
    private static final class Trade {
        private final boolean isBuy;
        private final Portfolio portfolio;
        private final Security security;
        /** Parts, au format Portfolio Performance (x 10^8). */
        private final long shares;
        /** Montant en centimes. */
        private final long amount;
        private final LocalDate date;

        private Trade(boolean isBuy, Portfolio portfolio, Security security, BigDecimal shares, BigDecimal euros,
                LocalDate date) {
            this.isBuy = isBuy;
            this.portfolio = portfolio;
            this.security = security;
            this.shares = toShares(shares);
            this.amount = toAmount(euros);
            this.date = date;
        }

        /** Achat au nominal. */
        private static Trade buy(Portfolio portfolio, Security security, BigDecimal shares, LocalDate date) {
            return new Trade(true, portfolio, security, shares, shares.multiply(NOMINAL), date);
        }

        /** Remboursement : nominal + gain. */
        private static Trade sell(Portfolio portfolio, Security security, BigDecimal shares, BigDecimal gain,
                LocalDate date) {
            return new Trade(false, portfolio, security, shares, shares.multiply(NOMINAL).add(gain), date);
        }
    }

}
