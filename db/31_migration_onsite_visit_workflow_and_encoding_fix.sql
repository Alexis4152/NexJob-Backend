-- ============================================================
-- Migracion 31:
-- 1) Flujo bidireccional de confirmacion y modificacion acordada
--    de visita previa en sitio (onsite_visit_status, onsite_visit_proposed_at,
--    onsite_visit_response_note).
-- 2) Reparacion idempotente UTF-8 de preguntas de categoria (aire-acondicionado,
--    albanileria, electricidad) y alcances semilla en service_offerings cuando
--    presenten caracteres corruptos (???, mojibake o reemplazo Unicode).
-- ============================================================

ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS onsite_visit_status VARCHAR(30) NOT NULL DEFAULT 'NINGUNA',
    ADD COLUMN IF NOT EXISTS onsite_visit_proposed_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS onsite_visit_response_note VARCHAR(500);

-- Backfill idempotente para contrataciones previas con visita en sitio solicitada
UPDATE bookings
SET onsite_visit_status = 'PENDIENTE_CLIENTE',
    onsite_visit_proposed_at = COALESCE(onsite_visit_proposed_at, scheduled_at)
WHERE requires_onsite_visit = TRUE
  AND onsite_visit_proposed_by = 'PROVIDER'
  AND status = 'SOLICITADO'
  AND onsite_visit_status = 'NINGUNA';

UPDATE bookings
SET onsite_visit_status = 'PENDIENTE_PRESTADOR',
    onsite_visit_proposed_at = COALESCE(onsite_visit_proposed_at, scheduled_at)
WHERE requires_onsite_visit = TRUE
  AND (onsite_visit_proposed_by IS NULL OR onsite_visit_proposed_by = 'CLIENT')
  AND status = 'SOLICITADO'
  AND onsite_visit_status = 'NINGUNA';

UPDATE bookings
SET onsite_visit_status = 'CONFIRMADA'
WHERE requires_onsite_visit = TRUE
  AND status <> 'SOLICITADO'
  AND onsite_visit_status = 'NINGUNA';

-- Reparacion UTF-8 de preguntas dinamicas de categorias con signos ??? / mojibake
UPDATE categories SET intake_fields_json = '[
  {"id":"serviceKind","label":"Tipo de servicio requerido","type":"SELECT","options":["Instalación de equipo nuevo","Desinstalación y reinstalación","Mantenimiento / limpieza","Reparación / revisión","Otro"]},
  {"id":"electricalReady","label":"¿Ya cuentas con preparación eléctrica (cableado y pastilla térmica dedicada) junto a donde irá el equipo?","type":"SELECT","options":["Sí, ya está lista junto al punto de instalación","No, requiero que el técnico la cotice e instale","No estoy seguro, necesito que el técnico lo revise en sitio"]},
  {"id":"installLocation","label":"¿Dónde se instalará la unidad exterior (compresor)?","type":"SELECT","options":["Planta baja / patio","Segundo piso / balcón","Azotea","Fachada en altura (requiere escalera larga)"]}
]'
WHERE slug = 'aire-acondicionado'
  AND (
    intake_fields_json IS NULL
    OR intake_fields_json LIKE '%??%'
    OR intake_fields_json LIKE '%?Ya cuentas%'
    OR intake_fields_json LIKE '%?Donde%'
    OR intake_fields_json LIKE '%Â¿%'
    OR intake_fields_json LIKE '%ï¿½%'
    OR intake_fields_json LIKE '%' || chr(65533) || '%'
  );

UPDATE categories SET intake_fields_json = '[
  {"id":"workType","label":"Tipo de trabajo de albañilería","type":"SELECT","options":["Construcción de muro o firme","Aplanado / repellado","Colocación de piso o azulejo","Reparación de humedad o grietas","Demolición y retiro de escombro","Otro"]},
  {"id":"materialsProvided","label":"¿Quién proporciona los materiales de construcción?","type":"SELECT","options":["Ya cuento con el material en el domicilio","Deseo que el prestador cotice mano de obra + material","Necesito que el prestador evalúe primero en una visita"]},
  {"id":"accessLevel","label":"Acceso al área de trabajo","type":"SELECT","options":["Planta baja con acceso directo","Piso superior por escaleras","Piso superior con elevador de carga"]}
]'
WHERE slug = 'albanileria'
  AND (
    intake_fields_json IS NULL
    OR intake_fields_json LIKE '%??%'
    OR intake_fields_json LIKE '%?Quien%'
    OR intake_fields_json LIKE '%Â¿%'
    OR intake_fields_json LIKE '%ï¿½%'
    OR intake_fields_json LIKE '%' || chr(65533) || '%'
  );

UPDATE categories SET intake_fields_json = '[
  {"id":"issueType","label":"Trabajo eléctrico requerido","type":"SELECT","options":["Instalación de centro de carga / pastillas","Cableado nuevo para equipo pesado (minisplit, bomba, estufa)","Corto circuito / falla eléctrica","Instalación de contactos, apagadores o lámparas","Otro"]},
  {"id":"hasMaterial","label":"¿Ya cuentas con el material eléctrico (cable, pastillas, contactos)?","type":"SELECT","options":["Sí, ya tengo todo el material","No, deseo que el prestador lo incluya / cotice","No estoy seguro qué calibre o piezas necesito"]}
]'
WHERE slug = 'electricidad'
  AND (
    intake_fields_json IS NULL
    OR intake_fields_json LIKE '%??%'
    OR intake_fields_json LIKE '%?Ya cuentas%'
    OR intake_fields_json LIKE '%Â¿%'
    OR intake_fields_json LIKE '%ï¿½%'
    OR intake_fields_json LIKE '%' || chr(65533) || '%'
  );

-- Reparacion UTF-8 en alcances semilla de service_offerings si se corrompieron acentos
UPDATE service_offerings
SET includes_description = 'Mano de obra de instalación básica, perforación estándar en muro de tabique/ladrillo, montaje de evaporadora y condensadora, conexión con kit básico del equipo (hasta 3 metros) y vacío del sistema.',
    excludes_description = 'Instalación eléctrica desde centro de carga, pastilla termomagnética dedicada, cableado adicional, tubería extra de cobre, soporte/ménsulas especiales o maniobras en alturas mayores a 3 metros.'
WHERE title = 'Instalacion de minisplit'
  AND (
    includes_description LIKE '%??%'
    OR includes_description LIKE '%Ã%'
    OR includes_description LIKE '%' || chr(65533) || '%'
    OR excludes_description LIKE '%??%'
    OR excludes_description LIKE '%Ã%'
    OR excludes_description LIKE '%' || chr(65533) || '%'
  );
