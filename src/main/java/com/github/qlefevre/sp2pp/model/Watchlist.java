package com.github.qlefevre.sp2pp.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Liste de suivi de titres (balise watchlist).
 */
public class Watchlist {
    private String name;
    private List<Security> securities = new ArrayList<>();

    public Watchlist() {
    }

    public Watchlist(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<Security> getSecurities() {
        return securities;
    }

    public void setSecurities(List<Security> securities) {
        this.securities = securities;
    }

    /** Ajoute le titre s'il n'est pas déjà dans la liste (un même produit peut être détenu sur plusieurs contrats). */
    public void addSecurity(Security security) {
        if (!this.securities.contains(security)) {
            this.securities.add(security);
        }
    }
}