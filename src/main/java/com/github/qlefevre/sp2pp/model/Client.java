package com.github.qlefevre.sp2pp.model;

import java.util.ArrayList;
import java.util.List;

import com.github.qlefevre.sp2pp.settings.Settings;

/**
 * Racine du fichier Portfolio Performance (balise client) : titres, listes de suivi, comptes, portefeuilles, taxonomies et
 * réglages.
 */
public class Client {
    private String id;
    private String version;
    private String baseCurrency;
    private List<Security> securities;
    private List<Watchlist> watchlists = new ArrayList<>();
    private List<Account> accounts = new ArrayList<>();
    private List<Portfolio> portfolios = new ArrayList<>();
    private List<Taxonomy> taxonomies = new ArrayList<>();
    private Settings settings;

    public Client(String id) {
        this.id = id;
        // Version du format de fichier : Portfolio Performance met à jour les versions antérieures à l'ouverture
        this.version = "68";
        this.baseCurrency = "EUR";
        this.securities = new ArrayList<>();
    }

    public void addSecurity(Security security) {
        this.securities.add(security);
    }

    public void addPortfolio(Portfolio portfolio) {
        this.portfolios.add(portfolio);
    }

    public void addWatchlist(Watchlist watchlist) {
        this.watchlists.add(watchlist);
    }

     public void addAccount(Account account)
    {
        accounts.add(account);
    }

    public List<Account> getAccounts()
    {
        return accounts;
    }

    public Settings getSettings() {
        return settings;
    }

    public void setSettings(Settings settings) {
        this.settings = settings;
    }


    // Getters
    public String getId() { return id; }
    public String getVersion() { return version; }
    public String getBaseCurrency() { return baseCurrency; }
    public List<Security> getSecurities() { return securities; }
    public List<Portfolio> getPortfolios() { return portfolios; }
    public List<Watchlist> getWatchlists() { return watchlists; }
    public List<Taxonomy> getTaxonomies() {      return taxonomies;    }
   
}
