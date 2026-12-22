package com.github.qlefevre.sp2pp.settings;

/**
 * Favori : lien web paramétré, ouvert depuis un titre. Non utilisé à ce jour.
 */
public class Bookmark {
    private String label;
    private String pattern;

    public Bookmark() {
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getPattern() {
        return pattern;
    }

    public void setPattern(String pattern) {
        this.pattern = pattern;
    }
}