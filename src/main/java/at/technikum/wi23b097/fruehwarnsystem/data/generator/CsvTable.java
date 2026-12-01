package at.technikum.wi23b097.fruehwarnsystem.data.generator;

import java.util.ArrayList;
import java.util.List;

/**
 * Tabelle in Textform, wie sie in eine CSV-Datei geschrieben wird (Zellen veränderbar, damit Datenfehler
 * eingebaut werden können).
 * <p>
 * Umsetzung TA-01 / TA-11.
 */
record CsvTable(String fileName, List<String> header, List<String[]> rows) {

    CsvTable(String fileName, List<String> header) {
        this(fileName, header, new ArrayList<>());
    }

    void add(Object... values) {
        String[] row = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            row[i] = values[i] == null ? "" : values[i].toString();
        }
        rows.add(row);
    }

    int column(String name) {
        int index = header.indexOf(name);
        if (index < 0) {
            throw new IllegalArgumentException("Spalte " + name + " fehlt in " + fileName);
        }
        return index;
    }
}
