package com.github.qlefevre.sp2pp.model;

/**
 * Cours d'un titre à une date. Les noms de champs courts sont ceux des attributs XML attendus par Portfolio Performance.
 */
public class Price {
    /** Date, au format ISO (aaaa-MM-jj). */
    private String t;
    /** Cours x 10^8 (1 000 € = 100000000000). */
    private String v;

    public Price(String date, String value) {
        this.t = date;
        this.v = value;
    }

    // Getters
    public String getT() { return t; }
    public String getV() { return v; }
}
