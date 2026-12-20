package com.example.catalog_service.controller;

import com.example.catalog_service.dto.AdjustmentRequest;
import com.example.catalog_service.dto.InventoryDetail;
import com.example.catalog_service.dto.InventoryFilter;
import com.example.catalog_service.dto.InventoryPage;
import com.example.catalog_service.dto.InventoryRow;
import com.example.catalog_service.dto.ThresholdRequest;
import com.example.catalog_service.service.InventoryAdminService;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only (enforced by the security config for /api/admin/**). */
@RestController
@RequestMapping("/api/admin/inventory")
@RequiredArgsConstructor
public class InventoryAdminController {
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.of("Asia/Kolkata"));
    private final InventoryAdminService inventory;

    /** q matches product name or SKU; sort: name_asc (default), name_desc, available_asc/desc, updated_asc/desc. */
    @GetMapping
    public InventoryPage list(@RequestParam(required = false) String q, @RequestParam(required = false) Long brandId,
            @RequestParam(required = false) Long categoryId, @RequestParam(required = false) Long subcategoryId,
            @RequestParam(required = false) String status, @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return inventory.list(new InventoryFilter(q, brandId, categoryId, subcategoryId, status), sort, page, size);
    }

    /** CSV of the same filtered list (up to 10,000 rows) for spreadsheets. */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String q,
            @RequestParam(required = false) Long brandId, @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long subcategoryId, @RequestParam(required = false) String status,
            @RequestParam(required = false) String sort) {
        StringBuilder csv = new StringBuilder(
                "SKU,Product,Brand,Category,Subcategory,On hand,Reserved,Available,Low-stock threshold,Status,Last updated (IST)\r\n");
        for (InventoryRow row : inventory.export(new InventoryFilter(q, brandId, categoryId, subcategoryId, status), sort)) {
            csv.append(cell(row.sku())).append(',').append(cell(row.name())).append(',').append(cell(row.brand()))
                    .append(',').append(cell(row.category())).append(',').append(cell(row.subcategory())).append(',')
                    .append(row.onHand()).append(',').append(row.reserved()).append(',').append(row.available())
                    .append(',').append(row.lowStockThreshold()).append(',').append(row.status()).append(',')
                    .append(row.updatedAt() == null ? "" : STAMP.format(row.updatedAt())).append("\r\n");
        }
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"rigforge-inventory.csv\"")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/{productId}")
    public InventoryDetail detail(@PathVariable Long productId, @RequestParam(defaultValue = "100") int movements) {
        return inventory.detail(productId, movements);
    }

    @PostMapping("/{productId}/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    public InventoryDetail adjust(@PathVariable Long productId, @Valid @RequestBody AdjustmentRequest request,
            Principal admin) {
        return inventory.adjust(productId, request, admin.getName());
    }

    @PatchMapping("/{productId}/threshold")
    public InventoryRow threshold(@PathVariable Long productId, @Valid @RequestBody ThresholdRequest request) {
        return inventory.updateThreshold(productId, request);
    }

    /** Quotes the cell and defuses spreadsheet formulas (=, +, -, @ at the start). */
    private static String cell(String value) {
        if (value == null) return "";
        String safe = !value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
