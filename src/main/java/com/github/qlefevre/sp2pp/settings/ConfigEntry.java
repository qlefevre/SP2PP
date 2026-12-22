package com.github.qlefevre.sp2pp.settings;

/**
 * Entrée de {@link ConfigurationSets} : une clé et ses configurations. Clés utilisées : « client-filter-definitions »
 * (filtres de portefeuilles) et « client-filter-selection » (filtre choisi dans chaque vue).
 */
public class ConfigEntry {
    private String string;
    private ConfigSet configSet;

    public ConfigEntry() {
    }

    public String getString() {
        return string;
    }

    public void setString(String string) {
        this.string = string;
    }

    public ConfigSet getConfigSet() {
        return configSet;
    }

    public void setConfigSet(ConfigSet configSet) {
        this.configSet = configSet;
    }
}