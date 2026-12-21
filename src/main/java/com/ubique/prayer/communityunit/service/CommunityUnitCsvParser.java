package com.ubique.prayer.communityunit.service;

import com.ubique.prayer.communityunit.domain.CellCategory;
import com.ubique.prayer.communityunit.domain.UnitType;
import com.ubique.prayer.communityunit.dto.CreateCommunityUnitRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.PushbackReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class CommunityUnitCsvParser {
    private static final List<String> HEADER = List.of("unittype", "name", "cellcategory", "description");

    public List<CreateCommunityUnitRequest> parse(byte[] bytes) {
        String csv = new String(bytes, StandardCharsets.UTF_8);
        if (!csv.isEmpty() && csv.charAt(0) == '\uFEFF') csv = csv.substring(1);

        List<List<String>> rows;
        try {
            rows = parseRows(csv);
        } catch (IOException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CSV 형식을 읽을 수 없습니다.", exception);
        }
        if (rows.size() < 2 || !normalizeHeader(rows.get(0)).equals(HEADER)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "첫 행은 unitType,name,cellCategory,description 헤더여야 합니다.");
        }

        List<CreateCommunityUnitRequest> requests = new ArrayList<>();
        for (int index = 1; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            if (row.stream().allMatch(String::isBlank)) continue;
            if (row.size() != HEADER.size()) {
                throw rowError(index + 1, "열은 4개여야 합니다.");
            }
            try {
                UnitType type = UnitType.valueOf(row.get(0).trim().toUpperCase(Locale.ROOT));
                String name = row.get(1).trim();
                if (name.isBlank()) throw new IllegalArgumentException("name이 비어 있습니다.");
                CellCategory category = row.get(2).isBlank()
                        ? null : CellCategory.valueOf(row.get(2).trim().toUpperCase(Locale.ROOT));
                if ((type == UnitType.CELL) != (category != null)) {
                    throw new IllegalArgumentException("CELL은 cellCategory가 필요하고 나머지는 비워야 합니다.");
                }
                if (name.length() > 100) throw new IllegalArgumentException("name은 100자 이하여야 합니다.");
                requests.add(new CreateCommunityUnitRequest(type, name, category, row.get(3)));
            } catch (IllegalArgumentException exception) {
                throw rowError(index + 1, exception.getMessage());
            }
        }
        if (requests.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "등록할 조직이 없습니다.");
        }
        return requests;
    }

    private static List<String> normalizeHeader(List<String> header) {
        return header.stream().map(value -> value.trim().toLowerCase(Locale.ROOT)).toList();
    }

    private static ResponseStatusException rowError(int row, String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, row + "행: " + message);
    }

    private static List<List<String>> parseRows(String csv) throws IOException {
        PushbackReader reader = new PushbackReader(new StringReader(csv), 1);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean afterQuote = false;
        int value;
        while ((value = reader.read()) != -1) {
            char ch = (char) value;
            if (quoted) {
                if (ch == '"') {
                    int next = reader.read();
                    if (next == '"') field.append('"');
                    else {
                        quoted = false;
                        afterQuote = true;
                        if (next != -1) reader.unread(next);
                    }
                } else field.append(ch);
                continue;
            }
            if (afterQuote && ch != ',' && ch != '\n' && ch != '\r' && !Character.isWhitespace(ch)) {
                throw new IllegalArgumentException("따옴표 뒤에 잘못된 문자가 있습니다.");
            }
            if (ch == '"' && field.length() == 0 && !afterQuote) quoted = true;
            else if (ch == ',' ) { row.add(field.toString()); field.setLength(0); afterQuote = false; }
            else if (ch == '\n' || ch == '\r') {
                if (ch == '\r') {
                    int next = reader.read();
                    if (next != '\n' && next != -1) reader.unread(next);
                }
                row.add(field.toString());
                rows.add(row);
                row = new ArrayList<>(); field.setLength(0); afterQuote = false;
            } else if (!afterQuote) field.append(ch);
        }
        if (quoted) throw new IllegalArgumentException("닫히지 않은 따옴표가 있습니다.");
        if (!row.isEmpty() || field.length() > 0 || afterQuote) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }
}
