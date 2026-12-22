package com.github.qlefevre.sp2pp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellReference;

/**
 * Lecture tolérante des cellules Excel : accepte les cellules texte, numériques ou formules (valeur en cache) et signale
 * précisément l'onglet, la ligne et la colonne en cas de valeur inexploitable.
 */
public final class ExcelCells {

    private static final DateTimeFormatter[] DATE_FORMATS = { DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd/MM/yyyy"), DateTimeFormatter.ofPattern("d/M/yyyy") };

    private ExcelCells() {
    }

    /** Valeur texte de la cellule, chaîne vide si elle est absente ou vide. */
    public static String getString(Row row, int column) {
        Cell cell = row.getCell(column);
        if (cell == null) {
            return "";
        }
        switch (effectiveType(cell)) {
            case STRING:
                return cell.getStringCellValue().trim();
            case NUMERIC:
                return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            default:
                return "";
        }
    }

    /** Valeur numérique obligatoire de la cellule (nombre ou texte du type « 1 234,56 »). */
    public static BigDecimal getNumber(Row row, int column) {
        Cell cell = row.getCell(column);
        CellType type = cell == null ? CellType.BLANK : effectiveType(cell);
        if (type == CellType.NUMERIC) {
            return BigDecimal.valueOf(cell.getNumericCellValue());
        }
        if (type == CellType.STRING) {
            String text = cell.getStringCellValue().replace("\u00a0", "").replace(" ", "").replace("€", "")
                    .replace(',', '.');
            try {
                return new BigDecimal(text);
            } catch (NumberFormatException e) {
                throw error(row, column, "nombre attendu, valeur trouvée [" + cell.getStringCellValue() + "]");
            }
        }
        throw error(row, column, "nombre attendu, cellule vide");
    }

    /** Date obligatoire de la cellule (date Excel ou texte aaaa-mm-jj / jj/mm/aaaa). */
    public static LocalDate getDate(Row row, int column) {
        Cell cell = row.getCell(column);
        CellType type = cell == null ? CellType.BLANK : effectiveType(cell);
        if (type == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            Date date = cell.getDateCellValue();
            return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        }
        if (type == CellType.STRING) {
            String text = cell.getStringCellValue().trim();
            for (DateTimeFormatter format : DATE_FORMATS) {
                try {
                    return LocalDate.parse(text, format);
                } catch (DateTimeParseException e) {
                    // format suivant
                }
            }
            throw error(row, column, "date attendue, valeur trouvée [" + text + "]");
        }
        throw error(row, column, "date attendue");
    }

    /** Localisation lisible d'une cellule : onglet, ligne et colonne au format Excel. */
    public static String location(Row row, int column) {
        return "onglet [" + row.getSheet().getSheetName() + "], cellule "
                + new CellReference(row.getRowNum(), column).formatAsString();
    }

    private static IllegalArgumentException error(Row row, int column, String message) {
        return new IllegalArgumentException(location(row, column) + " : " + message);
    }

    private static CellType effectiveType(Cell cell) {
        return cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
    }
}
