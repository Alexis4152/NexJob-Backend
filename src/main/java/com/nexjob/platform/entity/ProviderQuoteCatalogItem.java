package com.nexjob.platform.entity;

import com.nexjob.platform.enums.QuoteItemType;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Concepto, material o mano de obra frecuente guardado por un prestador en su catalogo personal
 * para reutilizarlo con un clic al armar cotizaciones (con unidad, cantidad sugerida y costo
 * unitario precargados).
 */
@Entity
@Table(name = "provider_quote_catalog_items")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProviderQuoteCatalogItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "provider_profile_id", nullable = false)
    private ProviderProfile provider;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @Column(nullable = false, length = 200)
    private String concept;

    @Column(name = "default_quantity", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal defaultQuantity = BigDecimal.ONE;

    @Column(nullable = false, length = 40)
    @Builder.Default
    private String unit = "pieza";

    @Column(name = "unit_cost", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal unitCost = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 30)
    @Builder.Default
    private QuoteItemType itemType = QuoteItemType.MATERIAL;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}
