package com.github.qlefevre.sp2pp.settings;

/**
 * Enveloppe imposée par la structure du XML autour de {@link Configurations}.
 */
public class ConfigSet {
    private Configurations configurations;

    public ConfigSet() {
    }

    public Configurations getConfigurations() {
        return configurations;
    }

    public void setConfigurations(Configurations configurations) {
        this.configurations = configurations;
    }
}