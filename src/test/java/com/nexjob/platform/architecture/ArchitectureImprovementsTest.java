package com.nexjob.platform.architecture;

import com.nexjob.platform.dto.ApiResponse;
import com.nexjob.platform.dto.request.ServiceOfferingRequest;
import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.entity.Category;
import com.nexjob.platform.entity.CategoryIntakeField;
import com.nexjob.platform.entity.PostalCode;
import com.nexjob.platform.entity.Review;
import com.nexjob.platform.entity.ServiceOffering;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.IntakeFieldType;
import com.nexjob.platform.enums.PriceType;
import com.nexjob.platform.exception.GlobalExceptionHandler;
import com.nexjob.platform.mapper.CategoryMapper;
import com.nexjob.platform.mapper.ReviewMapper;
import com.nexjob.platform.repository.PostalCodeRepository;
import com.nexjob.platform.service.PostalCodeLookupService;
import com.nexjob.platform.util.AfterCommitRunner;
import com.nexjob.platform.util.ContactLeakSanitizer;
import com.nexjob.platform.util.GeoUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ArchitectureImprovementsTest {

    private final GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

    @AfterEach
    void cleanupSync() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("AfterCommitRunner: no ejecuta efectos secundarios si la transaccion hace ROLLBACK y si los ejecuta tras COMMIT")
    void afterCommitRunner_shouldOnlyRunAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        AtomicBoolean executed = new AtomicBoolean(false);

        AfterCommitRunner.run(() -> executed.set(true));

        // Aun no se ha hecho commit
        assertThat(executed.get()).isFalse();

        // Simulamos commit exitoso invocando las sincronizaciones registradas
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }
        assertThat(executed.get()).isTrue();
    }

    @Test
    @DisplayName("ContactLeakSanitizer: oculta telefonos, correos y links externos pero conserva texto normal")
    void contactLeakSanitizer_shouldMaskSensitiveContactPatterns() {
        var clean = ContactLeakSanitizer.sanitize("Necesito reparar 2 puertas de 80x200 cm");
        assertThat(clean.wasFiltered()).isFalse();
        assertThat(clean.content()).isEqualTo("Necesito reparar 2 puertas de 80x200 cm");

        var leaked = ContactLeakSanitizer.sanitize("Marcame al +52 55-1234-5678 o escribe a test@correo.mx o https://wa.me/5215512345678");
        assertThat(leaked.wasFiltered()).isTrue();
        assertThat(leaked.content())
                .doesNotContain("55-1234-5678")
                .doesNotContain("test@correo.mx")
                .doesNotContain("wa.me")
                .contains(ContactLeakSanitizer.FILTERED_PLACEHOLDER);
    }

    @Test
    @DisplayName("GeoUtils.boundingBox: incluye coordenadas dentro del radio y excluye ciudades lejanas")
    void boundingBox_shouldBoundCoordinatesCorrectly() {
        // Centro de CDMX: 19.432608, -99.133209, radio 25 km
        double cdmxLat = 19.432608;
        double cdmxLng = -99.133209;
        GeoUtils.BoundingBox box = GeoUtils.boundingBox(cdmxLat, cdmxLng, 25.0);

        // Coyoacan (~10 km) debe caer dentro del BoundingBox
        double coyoacanLat = 19.3467;
        double coyoacanLng = -99.1617;
        assertThat(coyoacanLat).isBetween(box.minLat().doubleValue(), box.maxLat().doubleValue());
        assertThat(coyoacanLng).isBetween(box.minLng().doubleValue(), box.maxLng().doubleValue());

        // Guadalajara (~460 km) debe quedar fuera del BoundingBox
        double gdlLat = 20.659699;
        double gdlLng = -103.349609;
        boolean gdlInside = gdlLat >= box.minLat().doubleValue() && gdlLat <= box.maxLat().doubleValue()
                && gdlLng >= box.minLng().doubleValue() && gdlLng <= box.maxLng().doubleValue();
        assertThat(gdlInside).isFalse();
    }

    @Test
    @DisplayName("GlobalExceptionHandler: incluye campos RFC 7807 (Problem Details) y mapa fieldErrors estructurado")
    void handleValidation_shouldReturnStructuredFieldErrors() throws NoSuchMethodException {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "bookingRequest");
        bindingResult.addError(new FieldError("bookingRequest", "addressLine", "La direccion es obligatoria"));
        bindingResult.addError(new FieldError("bookingRequest", "scheduledAt", "La fecha es obligatoria"));

        Method dummyMethod = ArchitectureImprovementsTest.class.getDeclaredMethod("dummyEndpoint", String.class);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(
                new MethodParameter(dummyMethod, 0), bindingResult);

        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleValidation(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().isSuccess()).isFalse();
        assertThat(response.getBody().getMessage()).contains("La direccion es obligatoria", "La fecha es obligatoria");
        assertThat(response.getBody().getFieldErrors())
                .containsEntry("addressLine", "La direccion es obligatoria")
                .containsEntry("scheduledAt", "La fecha es obligatoria");
        // Campos RFC 7807 (Problem Details)
        assertThat(response.getBody().getStatus()).isEqualTo(400);
        assertThat(response.getBody().getTitle()).isEqualTo("Error de validacion");
        assertThat(response.getBody().getType().toString()).isEqualTo("https://api.nexjob.mx/problems/validation-error");
        assertThat(response.getBody().getDetail()).isEqualTo(response.getBody().getMessage());

        ProblemDetail problemDetail = response.getBody().toProblemDetail();
        assertThat(problemDetail.getStatus()).isEqualTo(400);
        assertThat(problemDetail.getTitle()).isEqualTo("Error de validacion");
        assertThat(problemDetail.getProperties()).containsKey("fieldErrors");
    }

    @Test
    @DisplayName("GlobalExceptionHandler: traduce conflicto de indice uq_bookings_provider_active_slot y bloqueo optimista a 409 Conflict con RFC 7807")
    void handleConcurrencyExceptions_shouldReturn409Conflict() {
        DataIntegrityViolationException slotConflict = new DataIntegrityViolationException(
                " duplicate key value violates unique constraint \"uq_bookings_provider_active_slot\"");
        ResponseEntity<ApiResponse<Void>> slotRes = exceptionHandler.handleDataIntegrity(slotConflict);
        assertThat(slotRes.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(slotRes.getBody().getMessage()).contains("El prestador ya tiene una visita agendada");
        assertThat(slotRes.getBody().getStatus()).isEqualTo(409);
        assertThat(slotRes.getBody().getType().toString()).endsWith("/schedule-slot-conflict");

        ObjectOptimisticLockingFailureException optEx = new ObjectOptimisticLockingFailureException("Booking", 1L);
        ResponseEntity<ApiResponse<Void>> optRes = exceptionHandler.handleOptimisticLock(optEx);
        assertThat(optRes.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(optRes.getBody().getMessage()).contains("fue modificado simultaneamente");
        assertThat(optRes.getBody().getStatus()).isEqualTo(409);
        assertThat(optRes.getBody().getType().toString()).endsWith("/optimistic-lock-conflict");
    }

    @Test
    @DisplayName("MapStruct + Java Records: mapea entidades JPA a Records inmutables en CategoryMapper y ReviewMapper")
    void mapStructMappers_shouldMapEntitiesToRecordDtos() {
        CategoryMapper categoryMapper = Mappers.getMapper(CategoryMapper.class);
        Category category = Category.builder()
                .id(7L)
                .name("Carpinteria")
                .slug("carpinteria")
                .description("Muebles a medida")
                .icon("hammer")
                .intakeFields(List.of(
                        CategoryIntakeField.builder()
                                .id("medidas")
                                .label("Medidas aproximadas")
                                .type(IntakeFieldType.TEXT)
                                .unit("cm")
                                .build()
                ))
                .build();

        var catDto = categoryMapper.toResponse(category);
        assertThat(catDto.id()).isEqualTo(7L);
        assertThat(catDto.name()).isEqualTo("Carpinteria");
        assertThat(catDto.intakeFields()).hasSize(1);
        assertThat(catDto.intakeFields().get(0).id()).isEqualTo("medidas");

        ReviewMapper reviewMapper = Mappers.getMapper(ReviewMapper.class);
        Review review = Review.builder()
                .id(15L)
                .booking(Booking.builder()
                        .id(99L)
                        .service(ServiceOffering.builder().id(500L).title("Closet empotrado").build())
                        .build())
                .client(User.builder().firstName("Laura").lastName("Mendez").build())
                .rating(5)
                .comment("Excelente acabado")
                .providerReply("Muchas gracias Laura, estamos a tus ordenes")
                .build();

        var revDto = reviewMapper.toResponse(review);
        assertThat(revDto.id()).isEqualTo(15L);
        assertThat(revDto.bookingId()).isEqualTo(99L);
        assertThat(revDto.serviceId()).isEqualTo(500L);
        assertThat(revDto.serviceTitle()).isEqualTo("Closet empotrado");
        assertThat(revDto.clientFirstName()).isEqualTo("Laura");
        assertThat(revDto.rating()).isEqualTo(5);
        assertThat(revDto.providerReply()).isEqualTo("Muchas gracias Laura, estamos a tus ordenes");
    }

    @Test
    @DisplayName("PostalCodeLookupService.lookupDetails: devuelve ciudades, municipio y colonias sin duplicados")
    void lookupDetails_shouldReturnDistinctCitiesAndNeighborhoods() {
        PostalCodeRepository repo = mock(PostalCodeRepository.class);
        PostalCode row1 = new PostalCode();
        row1.setPostalCode("06000");
        row1.setPlaceName("Centro (Area 1)");
        row1.setAdminName1("Distrito Federal");
        row1.setAdminName2("Cuauhtemoc");
        row1.setAdminName3("Ciudad de Mexico");
        row1.setLatitude(new BigDecimal("19.432600"));
        row1.setLongitude(new BigDecimal("-99.133200"));

        PostalCode row2 = new PostalCode();
        row2.setPostalCode("06000");
        row2.setPlaceName("Centro (Area 2)");
        row2.setAdminName1("Distrito Federal");
        row2.setAdminName2("Cuauhtemoc");
        row2.setAdminName3("Ciudad de Mexico");
        row2.setLatitude(new BigDecimal("19.434600"));
        row2.setLongitude(new BigDecimal("-99.135200"));

        when(repo.findByPostalCode("06000")).thenReturn(List.of(row1, row2));
        PostalCodeLookupService service = new PostalCodeLookupService(repo);

        var result = service.lookupDetails("06000");
        assertThat(result).isPresent();
        assertThat(result.get().state()).isEqualTo("Ciudad de México");
        assertThat(result.get().municipality()).isEqualTo("Cuauhtemoc");
        assertThat(result.get().cities()).containsExactly("Ciudad de Mexico", "Cuauhtemoc", "Cuauhtemoc, Ciudad de Mexico");
        assertThat(result.get().neighborhoods()).containsExactly("Centro (Area 1)", "Centro (Area 2)");
    }

    @Test
    @DisplayName("ServiceOfferingRequest: permite precio nulo o $0 en servicios COTIZACION y exige precio > 0 en FIJO/POR_HORA")
    void serviceOfferingRequest_shouldAllowNullPriceForCotizacionOnly() {
        ServiceOfferingRequest cotizacionSinPrecio = new ServiceOfferingRequest();
        cotizacionSinPrecio.setPriceType(PriceType.COTIZACION);
        cotizacionSinPrecio.setPrice(null);
        assertThat(cotizacionSinPrecio.isPriceValidForType()).isTrue();

        ServiceOfferingRequest fijoSinPrecio = new ServiceOfferingRequest();
        fijoSinPrecio.setPriceType(PriceType.FIJO);
        fijoSinPrecio.setPrice(null);
        assertThat(fijoSinPrecio.isPriceValidForType()).isFalse();

        ServiceOfferingRequest fijoCero = new ServiceOfferingRequest();
        fijoCero.setPriceType(PriceType.FIJO);
        fijoCero.setPrice(BigDecimal.ZERO);
        assertThat(fijoCero.isPriceValidForType()).isFalse();

        ServiceOfferingRequest fijoValido = new ServiceOfferingRequest();
        fijoValido.setPriceType(PriceType.FIJO);
        fijoValido.setPrice(new BigDecimal("450.00"));
        assertThat(fijoValido.isPriceValidForType()).isTrue();
    }

    @Test
    @DisplayName("ProviderProfileRepository.refreshRatingStats: usa CAST ANSI en lugar de :: para no colisionar con el parser de parametros de Spring Data JPA")
    void refreshRatingStats_shouldUseAnsiCastInsteadOfDoubleColon() throws NoSuchMethodException {
        Method method = com.nexjob.platform.repository.ProviderProfileRepository.class
                .getDeclaredMethod("refreshRatingStats", Long.class);
        org.springframework.data.jpa.repository.Query queryAnnotation =
                method.getAnnotation(org.springframework.data.jpa.repository.Query.class);

        assertThat(queryAnnotation).isNotNull();
        assertThat(queryAnnotation.nativeQuery()).isTrue();
        assertThat(queryAnnotation.value())
                .doesNotContain("::")
                .containsIgnoringCase("CAST(AVG(rating) AS numeric)");
    }

    @SuppressWarnings("unused")
    private void dummyEndpoint(String param) {
    }
}
