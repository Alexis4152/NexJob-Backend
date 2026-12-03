package com.nexjob.platform.service.impl;

import com.nexjob.platform.dto.request.ProviderQuoteCatalogItemRequest;
import com.nexjob.platform.dto.response.ProviderQuoteCatalogBundleResponse;
import com.nexjob.platform.dto.response.ProviderQuoteCatalogItemResponse;
import com.nexjob.platform.dto.response.QuoteKitTemplateResponse;
import com.nexjob.platform.dto.response.QuoteKitTemplateResponse.KitItemTemplate;
import com.nexjob.platform.entity.Category;
import com.nexjob.platform.entity.ProviderProfile;
import com.nexjob.platform.entity.ProviderQuoteCatalogItem;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.QuoteItemType;
import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.exception.ResourceNotFoundException;
import com.nexjob.platform.repository.CategoryRepository;
import com.nexjob.platform.repository.ProviderProfileRepository;
import com.nexjob.platform.repository.ProviderQuoteCatalogItemRepository;
import com.nexjob.platform.security.SecurityUtils;
import com.nexjob.platform.service.ProviderQuoteCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ProviderQuoteCatalogServiceImpl implements ProviderQuoteCatalogService {

    private static final BigDecimal MIN_DEFAULT_QUANTITY = BigDecimal.ONE;
    private static final BigDecimal MAX_DEFAULT_QUANTITY = new BigDecimal("99999.99");
    private static final BigDecimal MIN_UNIT_COST = new BigDecimal("0.01");
    private static final BigDecimal MAX_UNIT_COST = new BigDecimal("9999999.99");

    private final ProviderQuoteCatalogItemRepository catalogItemRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final CategoryRepository categoryRepository;

    private static final List<KitItemTemplate> GENERAL_SUGGESTED = List.of(
            item("Mano de obra especializada", 1, "servicio", 450, QuoteItemType.MANO_DE_OBRA),
            item("Traslado e instalacion en domicilio", 1, "servicio", 150, QuoteItemType.MANO_DE_OBRA),
            item("Servicio urgente / prioridad el mismo dia", 1, "servicio", 250, QuoteItemType.MANO_DE_OBRA),
            item("Materiales de fijacion y consumibles menores", 1, "lote", 120, QuoteItemType.MATERIAL)
    );

    private static final Map<String, List<KitItemTemplate>> SUGGESTED_BY_SLUG = Map.of(
            "electricidad", List.of(
                    item("Cable THW Cal. 12 (100% cobre)", 10, "metro", 24, QuoteItemType.MATERIAL),
                    item("Cable THW Cal. 10 (uso rudo / clima)", 10, "metro", 36, QuoteItemType.MATERIAL),
                    item("Pastilla termomagnetica 1 polo 20A/30A", 1, "pieza", 185, QuoteItemType.MATERIAL),
                    item("Centro de carga 2 a 4 circuitos", 1, "pieza", 420, QuoteItemType.MATERIAL),
                    item("Contacto duplex polarizado con placa y chalupa", 1, "juego", 145, QuoteItemType.MATERIAL),
                    item("Poliducto reforzado 3/4\" y conectores", 5, "metro", 18, QuoteItemType.MATERIAL),
                    item("Mano de obra por salida electrica", 1, "salida", 350, QuoteItemType.MANO_DE_OBRA),
                    item("Uso de equipo de medicion y guia jalacables", 1, "servicio", 150, QuoteItemType.HERRAMIENTA)
            ),
            "aire-acondicionado", List.of(
                    item("Mano de obra instalacion basica de minisplit", 1, "servicio", 1200, QuoteItemType.MANO_DE_OBRA),
                    item("Base de herreria / mensulas para compresor", 1, "juego", 380, QuoteItemType.MATERIAL),
                    item("Metro adicional de tuberia de cobre y aislamiento", 1, "metro", 420, QuoteItemType.MATERIAL),
                    item("Pastilla termomagnetica 2 polos 220V con gabinete", 1, "juego", 360, QuoteItemType.MATERIAL),
                    item("Bomba de vacio y manometros digitales", 1, "servicio", 200, QuoteItemType.HERRAMIENTA)
            ),
            "plomeria", List.of(
                    item("Tubo y conexiones CPVC / Tuboplus 1/2\"", 3, "metro", 65, QuoteItemType.MATERIAL),
                    item("Valvula de esfera / llave de paso 1/2\"", 1, "pieza", 160, QuoteItemType.MATERIAL),
                    item("Kit de mangueras coflex y cinta teflon", 1, "juego", 190, QuoteItemType.MATERIAL),
                    item("Mano de obra reparacion / plomeria", 1, "servicio", 450, QuoteItemType.MANO_DE_OBRA),
                    item("Termofusora / equipo de desazolve profesional", 1, "servicio", 180, QuoteItemType.HERRAMIENTA)
            ),
            "carpinteria", List.of(
                    item("Tablero MDF enchapado / Melamina 16mm", 1, "hoja", 1150, QuoteItemType.MATERIAL),
                    item("Madera de pino estufada cepillada", 1, "tablón", 380, QuoteItemType.MATERIAL),
                    item("Correderas telescopicas de cierre suave", 1, "par", 220, QuoteItemType.MATERIAL),
                    item("Bisagras bidimensionales y herrajes", 4, "pieza", 45, QuoteItemType.MATERIAL),
                    item("Barniz de poliuretano y sellador", 1, "lote", 480, QuoteItemType.MATERIAL),
                    item("Mano de obra fabricacion y armado en taller", 1, "servicio", 1800, QuoteItemType.MANO_DE_OBRA)
            ),
            "albanileria", List.of(
                    item("Saco de cemento gris / mortero 50kg", 1, "bulto", 245, QuoteItemType.MATERIAL),
                    item("Adhesivo / pegazulejo de alta resistencia", 1, "bulto", 195, QuoteItemType.MATERIAL),
                    item("Mano de obra colocacion de piso o azulejo", 1, "m2", 220, QuoteItemType.MANO_DE_OBRA),
                    item("Mano de obra aplanado / repellado fino", 1, "m2", 180, QuoteItemType.MANO_DE_OBRA),
                    item("Retiro de cascajo y limpieza del area", 1, "servicio", 450, QuoteItemType.MANO_DE_OBRA)
            ),
            "pintura", List.of(
                    item("Cubeta 19L pintura vinil-acrilica lavable", 1, "cubeta", 1650, QuoteItemType.MATERIAL),
                    item("Sellador vinilico, lija, plastico protector y masking", 1, "lote", 320, QuoteItemType.MATERIAL),
                    item("Resane de grietas y preparacion de superficie", 1, "servicio", 400, QuoteItemType.MANO_DE_OBRA),
                    item("Mano de obra aplicacion de pintura a 2 manos", 10, "m2", 65, QuoteItemType.MANO_DE_OBRA)
            )
    );

    private static final Map<String, List<QuoteKitTemplateResponse>> KITS_BY_SLUG = Map.of(
            "electricidad", List.of(
                    QuoteKitTemplateResponse.builder()
                            .id("elec-centro-carga")
                            .categorySlug("electricidad")
                            .name("⚡ Kit Centro de Carga y Pastillas")
                            .description("Ideal para instalacion o renovacion de centro de carga de 2 a 4 circuitos con cableado base.")
                            .recommendedTrigger("Instalacion de centro de carga / pastillas")
                            .items(List.of(
                                    item("Centro de carga QOD 2 a 4 polos sobreponer/empotrar", 1, "pieza", 420, QuoteItemType.MATERIAL),
                                    item("Pastilla termomagnetica 20A / 30A", 2, "pieza", 185, QuoteItemType.MATERIAL),
                                    item("Cable THW Cal. 10 (alimentacion principal)", 6, "metro", 36, QuoteItemType.MATERIAL),
                                    item("Mano de obra instalacion, peinado de tablero y balanceo", 1, "servicio", 850, QuoteItemType.MANO_DE_OBRA)
                            ))
                            .build(),
                    QuoteKitTemplateResponse.builder()
                            .id("elec-circuito-pesado")
                            .categorySlug("electricidad")
                            .name("🔌 Kit Circuito Dedicado (Minisplit / Bomba / Estufa)")
                            .description("Linea independiente desde el centro de carga con canalizacion, cable calibre 10 y pastilla dedicada.")
                            .recommendedTrigger("Cableado nuevo para equipo pesado")
                            .items(List.of(
                                    item("Cable THW Cal. 10 (fase, neutro y tierra fisica)", 25, "metro", 36, QuoteItemType.MATERIAL),
                                    item("Pastilla termomagnetica dedicada 20A/30A", 1, "pieza", 195, QuoteItemType.MATERIAL),
                                    item("Poliducto / canaleta PVC, abrazaderas y taquetes", 10, "metro", 22, QuoteItemType.MATERIAL),
                                    item("Mano de obra tendido de circuito y conexion segura", 1, "servicio", 750, QuoteItemType.MANO_DE_OBRA)
                            ))
                            .build(),
                    QuoteKitTemplateResponse.builder()
                            .id("elec-contactos-luminarias")
                            .categorySlug("electricidad")
                            .name("💡 Kit Contactos, Apagadores o Luminarias")
                            .description("Instalacion o reemplazo de salidas electricas residenciales con material y mano de obra.")
                            .recommendedTrigger("Instalacion de contactos, apagadores o lamparas")
                            .items(List.of(
                                    item("Contacto duplex / apagador con placa y chasis", 2, "juego", 145, QuoteItemType.MATERIAL),
                                    item("Cable THW Cal. 12 para puentes y derivaciones", 8, "metro", 24, QuoteItemType.MATERIAL),
                                    item("Conectores capuchon y cinta aislante profesional", 1, "lote", 95, QuoteItemType.MATERIAL),
                                    item("Mano de obra por instalacion de salidas", 2, "salida", 280, QuoteItemType.MANO_DE_OBRA)
                            ))
                            .build(),
                    QuoteKitTemplateResponse.builder()
                            .id("elec-corto-falla")
                            .categorySlug("electricidad")
                            .name("🔍 Kit Diagnostico y Reparacion de Corto / Falla")
                            .description("Rastreo de corto circuito con multimetro/amperimetro y reparacion de linea danada.")
                            .recommendedTrigger("Corto circuito / falla electrica")
                            .items(List.of(
                                    item("Diagnostico con multimetro y rastreo de circuito en falla", 1, "servicio", 450, QuoteItemType.HERRAMIENTA),
                                    item("Tramo de cable THW Cal. 12 para reposicion de linea quemada", 5, "metro", 24, QuoteItemType.MATERIAL),
                                    item("Conectores aislados y empalmes de seguridad", 1, "lote", 110, QuoteItemType.MATERIAL),
                                    item("Mano de obra reparacion y pruebas de carga", 1, "servicio", 400, QuoteItemType.MANO_DE_OBRA)
                            ))
                            .build()
            ),
            "aire-acondicionado", List.of(
                    QuoteKitTemplateResponse.builder()
                            .id("ac-instalacion-completa")
                            .categorySlug("aire-acondicionado")
                            .name("❄️ Kit Instalacion Minisplit + Preparacion Electrica")
                            .description("Instalacion de evaporadora y condensadora incluyendo linea electrica y pastilla termica.")
                            .recommendedTrigger("No, requiero que el tecnico la cotice e instale")
                            .items(List.of(
                                    item("Mano de obra instalacion de minisplit y vacio de sistema", 1, "servicio", 1400, QuoteItemType.MANO_DE_OBRA),
                                    item("Base de herreria reforzada y taquetes expansivos", 1, "juego", 380, QuoteItemType.MATERIAL),
                                    item("Cableado electrico uso rudo y pastilla termomagnetica dedicada", 1, "paquete", 850, QuoteItemType.MATERIAL),
                                    item("Uso de bomba de vacio y manometros digitales", 1, "servicio", 200, QuoteItemType.HERRAMIENTA)
                            ))
                            .build(),
                    QuoteKitTemplateResponse.builder()
                            .id("ac-mantenimiento")
                            .categorySlug("aire-acondicionado")
                            .name("🧼 Kit Mantenimiento Preventivo Profundo")
                            .description("Lavado a presion con funda recolectora, desinfeccion de serpentin y revision de amperaje/gas.")
                            .recommendedTrigger("Mantenimiento / limpieza")
                            .items(List.of(
                                    item("Quimico desincrustante biodegradable y sanitizante", 1, "lote", 180, QuoteItemType.MATERIAL),
                                    item("Lavado con hidrolavadora y revision de presiones", 1, "servicio", 550, QuoteItemType.MANO_DE_OBRA)
                            ))
                            .build()
            ),
            "plomeria", List.of(
                    QuoteKitTemplateResponse.builder()
                            .id("plom-fuga-tuberia")
                            .categorySlug("plomeria")
                            .name("🚰 Kit Reparacion de Fuga Hidraulica")
                            .description("Sustitucion de tramo danado con conexiones termofusionadas o CPVC y prueba de presion.")
                            .recommendedTrigger("Fuga de agua")
                            .items(List.of(
                                    item("Tuberia, coples, codos y pegamento/termofusion", 1, "lote", 260, QuoteItemType.MATERIAL),
                                    item("Mano de obra deteccion, reparacion y prueba de hermeticidad", 1, "servicio", 550, QuoteItemType.MANO_DE_OBRA)
                            ))
                            .build()
            ),
            "carpinteria", List.of(
                    QuoteKitTemplateResponse.builder()
                            .id("carp-closet-mueble")
                            .categorySlug("carpinteria")
                            .name("🪚 Kit Fabricacion e Instalacion de Mueble a Medida")
                            .description("Estructura, herrajes de cierre suave, acabado y montaje nivelado en domicilio.")
                            .recommendedTrigger("Closet")
                            .items(List.of(
                                    item("Tableros de madera / MDF de primera calidad", 3, "hoja", 1150, QuoteItemType.MATERIAL),
                                    item("Juego de correderas, bisagras y jaladeras", 1, "lote", 650, QuoteItemType.MATERIAL),
                                    item("Mano de obra corte, armado, barnizado e instalacion", 1, "servicio", 2400, QuoteItemType.MANO_DE_OBRA),
                                    item("Flete y entrega en domicilio", 1, "servicio", 350, QuoteItemType.MANO_DE_OBRA)
                            ))
                            .build()
            ),
            "albanileria", List.of(
                    QuoteKitTemplateResponse.builder()
                            .id("alb-muro-reparacion")
                            .categorySlug("albanileria")
                            .name("🧱 Kit Albanileria (Mano de Obra + Material Base)")
                            .description("Preparacion de mezcla, ejecucion de obra civil y limpieza de area de trabajo.")
                            .recommendedTrigger("Deseo que el prestador cotice mano de obra + material")
                            .items(List.of(
                                    item("Cemento, arena y aditivos adherentes", 2, "bulto", 245, QuoteItemType.MATERIAL),
                                    item("Mano de obra de albanileria y nivelacion", 1, "servicio", 1200, QuoteItemType.MANO_DE_OBRA),
                                    item("Limpieza gruesa y encostalado de escombro", 1, "servicio", 350, QuoteItemType.MANO_DE_OBRA)
                            ))
                            .build()
            )
    );

    @Override
    @Transactional(readOnly = true)
    public ProviderQuoteCatalogBundleResponse getCatalogBundle(Long categoryId) {
        ProviderProfile provider = myProvider();
        Category category = categoryId != null ? categoryRepository.findById(categoryId).orElse(null) : null;
        String slug = category != null ? category.getSlug() : null;

        List<ProviderQuoteCatalogItemResponse> personalItems = catalogItemRepository
                .findByProvider_IdOrderByCreatedAtDesc(provider.getId())
                .stream()
                .filter(it -> categoryId == null || it.getCategory() == null || it.getCategory().getId().equals(categoryId))
                .map(this::toResponse)
                .toList();

        List<QuoteKitTemplateResponse> kits = (slug != null && KITS_BY_SLUG.containsKey(slug))
                ? KITS_BY_SLUG.get(slug)
                : List.of();

        List<KitItemTemplate> suggested = (slug != null && SUGGESTED_BY_SLUG.containsKey(slug))
                ? SUGGESTED_BY_SLUG.get(slug)
                : GENERAL_SUGGESTED;

        return ProviderQuoteCatalogBundleResponse.builder()
                .personalItems(personalItems)
                .categoryKits(kits)
                .suggestedConcepts(suggested)
                .build();
    }

    @Override
    @Transactional
    public ProviderQuoteCatalogItemResponse createPersonalItem(ProviderQuoteCatalogItemRequest request) {
        ProviderProfile provider = myProvider();
        Category category = request.getCategoryId() != null
                ? categoryRepository.findById(request.getCategoryId())
                        .orElseThrow(() -> new ResourceNotFoundException("Categoria no encontrada: " + request.getCategoryId()))
                : null;

        String concept = request.getConcept() != null ? request.getConcept().trim() : "";
        if (concept.isEmpty()) {
            throw new BusinessException("El concepto o material es obligatorio");
        }
        String unit = request.getUnit() != null ? request.getUnit().trim() : "";
        if (unit.isEmpty()) {
            throw new BusinessException("La unidad es obligatoria");
        }

        BigDecimal defaultQty = request.getDefaultQuantity() != null ? request.getDefaultQuantity() : BigDecimal.ONE;
        if (defaultQty.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("La cantidad sugerida no puede ser negativa");
        }
        if (defaultQty.compareTo(MIN_DEFAULT_QUANTITY) < 0) {
            throw new BusinessException("La cantidad minima para un concepto frecuente es 1");
        }
        if (defaultQty.compareTo(MAX_DEFAULT_QUANTITY) > 0) {
            throw new BusinessException("La cantidad sugerida excede el maximo permitido (99,999.99)");
        }
        if (defaultQty.stripTrailingZeros().scale() > 2) {
            throw new BusinessException("La cantidad sugerida solo permite hasta 2 decimales");
        }

        BigDecimal unitCost = request.getUnitCost();
        if (unitCost == null) {
            throw new BusinessException("El costo unitario es obligatorio");
        }
        if (unitCost.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("El costo unitario no puede ser negativo");
        }
        if (unitCost.compareTo(MIN_UNIT_COST) < 0) {
            throw new BusinessException("El costo unitario debe ser mayor a $0.00 MXN");
        }
        if (unitCost.compareTo(MAX_UNIT_COST) > 0) {
            throw new BusinessException("El costo unitario excede el limite permitido ($9,999,999.99 MXN)");
        }
        if (unitCost.stripTrailingZeros().scale() > 2) {
            throw new BusinessException("El costo unitario solo permite hasta 2 decimales");
        }

        QuoteItemType itemType = request.getItemType() != null ? request.getItemType() : QuoteItemType.MATERIAL;

        ProviderQuoteCatalogItem saved = catalogItemRepository.save(ProviderQuoteCatalogItem.builder()
                .provider(provider)
                .category(category)
                .concept(concept)
                .defaultQuantity(defaultQty.setScale(2, RoundingMode.HALF_UP))
                .unit(unit)
                .unitCost(unitCost.setScale(2, RoundingMode.HALF_UP))
                .itemType(itemType)
                .build());

        return toResponse(saved);
    }

    @Override
    @Transactional
    public void deletePersonalItem(Long itemId) {
        ProviderProfile provider = myProvider();
        ProviderQuoteCatalogItem item = catalogItemRepository.findByIdAndProvider_Id(itemId, provider.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Concepto de catalogo no encontrado: " + itemId));
        catalogItemRepository.delete(item);
    }

    private ProviderQuoteCatalogItemResponse toResponse(ProviderQuoteCatalogItem item) {
        return ProviderQuoteCatalogItemResponse.builder()
                .id(item.getId())
                .categoryId(item.getCategory() != null ? item.getCategory().getId() : null)
                .categoryName(item.getCategory() != null ? item.getCategory().getName() : null)
                .concept(item.getConcept())
                .defaultQuantity(item.getDefaultQuantity())
                .unit(item.getUnit())
                .unitCost(item.getUnitCost())
                .itemType(item.getItemType() != null ? item.getItemType().name() : QuoteItemType.MATERIAL.name())
                .build();
    }

    private ProviderProfile myProvider() {
        User user = SecurityUtils.getCurrentUserOrNull();
        if (user == null) {
            throw new ResourceNotFoundException("No hay sesion activa");
        }
        return providerProfileRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No tienes un perfil de prestador"));
    }

    private static KitItemTemplate item(String concept, double qty, String unit, double cost, QuoteItemType type) {
        return KitItemTemplate.builder()
                .concept(concept)
                .quantity(BigDecimal.valueOf(qty))
                .unit(unit)
                .unitCost(BigDecimal.valueOf(cost))
                .itemType(type.name())
                .build();
    }
}
