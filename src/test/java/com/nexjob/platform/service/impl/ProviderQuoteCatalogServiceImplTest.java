package com.nexjob.platform.service.impl;

import com.nexjob.platform.dto.request.ProviderQuoteCatalogItemRequest;
import com.nexjob.platform.dto.response.ProviderQuoteCatalogBundleResponse;
import com.nexjob.platform.dto.response.ProviderQuoteCatalogItemResponse;
import com.nexjob.platform.entity.Category;
import com.nexjob.platform.entity.ProviderProfile;
import com.nexjob.platform.entity.ProviderQuoteCatalogItem;
import com.nexjob.platform.entity.Role;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.QuoteItemType;
import com.nexjob.platform.enums.RoleName;
import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.repository.CategoryRepository;
import com.nexjob.platform.repository.ProviderProfileRepository;
import com.nexjob.platform.repository.ProviderQuoteCatalogItemRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProviderQuoteCatalogServiceImplTest {

    @Mock private ProviderQuoteCatalogItemRepository catalogItemRepository;
    @Mock private ProviderProfileRepository providerProfileRepository;
    @Mock private CategoryRepository categoryRepository;

    @InjectMocks
    private ProviderQuoteCatalogServiceImpl quoteCatalogService;

    private User providerUser;
    private ProviderProfile providerProfile;
    private Category electricityCategory;

    @BeforeEach
    void setUp() {
        providerUser = User.builder()
                .id(20L)
                .email("electricidad@demo.com")
                .role(Role.builder().id(2L).name(RoleName.PROVIDER).build())
                .build();

        providerProfile = ProviderProfile.builder()
                .id(100L)
                .user(providerUser)
                .businessName("Electricidad Ruiz")
                .build();

        electricityCategory = Category.builder()
                .id(3L)
                .name("Electricidad")
                .slug("electricidad")
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(providerUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Catalogo y Kits: devuelve los kits de Electricidad, conceptos sugeridos con precio y conceptos personales del prestador")
    void getCatalogBundle_shouldReturnKitsSuggestedAndPersonalItems() {
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(electricityCategory));

        ProviderQuoteCatalogItem savedItem = ProviderQuoteCatalogItem.builder()
                .id(1L)
                .provider(providerProfile)
                .category(electricityCategory)
                .concept("Cable THW Cal. 12 Indiana")
                .defaultQuantity(BigDecimal.TEN)
                .unit("metro")
                .unitCost(new BigDecimal("24.00"))
                .itemType(QuoteItemType.MATERIAL)
                .build();
        when(catalogItemRepository.findByProvider_IdOrderByCreatedAtDesc(100L)).thenReturn(List.of(savedItem));

        ProviderQuoteCatalogBundleResponse bundle = quoteCatalogService.getCatalogBundle(3L);

        assertThat(bundle.personalItems()).hasSize(1);
        assertThat(bundle.personalItems().get(0).concept()).isEqualTo("Cable THW Cal. 12 Indiana");
        assertThat(bundle.categoryKits()).isNotEmpty();
        assertThat(bundle.categoryKits().get(0).name()).contains("Centro de Carga");
        assertThat(bundle.suggestedConcepts()).isNotEmpty();
    }

    @Test
    @DisplayName("Guardar concepto frecuente: almacena el material con su unidad, tipo y costo unitario")
    void createPersonalItem_shouldSaveAndMapResponse() {
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(electricityCategory));
        when(catalogItemRepository.save(any(ProviderQuoteCatalogItem.class))).thenAnswer(inv -> {
            ProviderQuoteCatalogItem it = inv.getArgument(0);
            it.setId(55L);
            return it;
        });

        ProviderQuoteCatalogItemRequest req = new ProviderQuoteCatalogItemRequest();
        req.setCategoryId(3L);
        req.setConcept("Pastilla Square D 30A");
        req.setDefaultQuantity(BigDecimal.ONE);
        req.setUnit("pieza");
        req.setUnitCost(new BigDecimal("195.00"));
        req.setItemType(QuoteItemType.MATERIAL);

        ProviderQuoteCatalogItemResponse res = quoteCatalogService.createPersonalItem(req);

        assertThat(res.id()).isEqualTo(55L);
        assertThat(res.concept()).isEqualTo("Pastilla Square D 30A");
        assertThat(res.unitCost()).isEqualByComparingTo("195.00");
        verify(catalogItemRepository).save(any(ProviderQuoteCatalogItem.class));
    }

    @Test
    @DisplayName("Guardar concepto frecuente: rechaza cantidad menor a 1 o precio unitario <= 0 / negativo")
    void createPersonalItem_shouldRejectInvalidQuantityOrUnitCost() {
        when(providerProfileRepository.findByUser_Id(20L)).thenReturn(Optional.of(providerProfile));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(electricityCategory));

        ProviderQuoteCatalogItemRequest lowQtyReq = new ProviderQuoteCatalogItemRequest();
        lowQtyReq.setCategoryId(3L);
        lowQtyReq.setConcept("Cable calibre 12");
        lowQtyReq.setDefaultQuantity(new BigDecimal("0.5"));
        lowQtyReq.setUnit("metro");
        lowQtyReq.setUnitCost(new BigDecimal("24.00"));

        assertThatThrownBy(() -> quoteCatalogService.createPersonalItem(lowQtyReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cantidad minima");

        ProviderQuoteCatalogItemRequest zeroCostReq = new ProviderQuoteCatalogItemRequest();
        zeroCostReq.setCategoryId(3L);
        zeroCostReq.setConcept("Cable calibre 12");
        zeroCostReq.setDefaultQuantity(BigDecimal.ONE);
        zeroCostReq.setUnit("metro");
        zeroCostReq.setUnitCost(BigDecimal.ZERO);

        assertThatThrownBy(() -> quoteCatalogService.createPersonalItem(zeroCostReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("mayor a $0.00 MXN");

        ProviderQuoteCatalogItemRequest negCostReq = new ProviderQuoteCatalogItemRequest();
        negCostReq.setCategoryId(3L);
        negCostReq.setConcept("Cable calibre 12");
        negCostReq.setDefaultQuantity(BigDecimal.ONE);
        negCostReq.setUnit("metro");
        negCostReq.setUnitCost(new BigDecimal("-10.00"));

        assertThatThrownBy(() -> quoteCatalogService.createPersonalItem(negCostReq))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("no puede ser negativo");
    }
}
