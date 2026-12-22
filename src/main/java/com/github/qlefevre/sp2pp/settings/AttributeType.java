package com.github.qlefevre.sp2pp.settings;

/**
 * Définition d'un attribut personnalisé, nécessaire pour l'afficher en colonne dans Portfolio Performance. Non utilisé à ce
 * jour (voir D4 dans SPECS.md).
 */
public class AttributeType {
    private String id;
    private String name;
    private String columnLabel;
    private String source;
    private String target;
    private String type;
    private String converterClass;

    public AttributeType() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getColumnLabel() {
        return columnLabel;
    }

    public void setColumnLabel(String columnLabel) {
        this.columnLabel = columnLabel;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getTarget() {
        return target;
    }

    public void setTarget(String target) {
        this.target = target;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getConverterClass() {
        return converterClass;
    }

    public void setConverterClass(String converterClass) {
        this.converterClass = converterClass;
    }
}