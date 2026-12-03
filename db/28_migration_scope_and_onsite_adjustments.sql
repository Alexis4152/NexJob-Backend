-- ============================================================
-- Migracion 28:
-- 1) Alcance explicito en servicios (includes_description, excludes_description)
-- 2) Visita de levantamiento en sitio (requires_onsite_visit)
-- 3) Ajuste / cargo adicional en sitio (extra_charge_amount, extra_charge_reason, extra_charge_status)
-- 4) Checklist preventivo de preguntas por categoria (Aire acondicionado, Albanileria, Electricidad)
-- ============================================================

ALTER TABLE service_offerings
    ADD COLUMN IF NOT EXISTS includes_description VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS excludes_description VARCHAR(1000);

ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS requires_onsite_visit BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS extra_charge_amount NUMERIC(12,2),
    ADD COLUMN IF NOT EXISTS extra_charge_reason VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS extra_charge_status VARCHAR(20) NOT NULL DEFAULT 'NINGUNO';

-- Poblar alcances explicitos en servicios semilla existentes
UPDATE service_offerings
SET includes_description = 'Mano de obra de instalacion basica, perforacion estandar en muro de tabique/ladrillo, montaje de evaporadora y condensadora, conexion con kit basico del equipo (hasta 3 metros) y vacío del sistema.',
    excludes_description = 'Instalacion electrica desde centro de carga, pastilla termomagnetica dedicada, cableado adicional, tuberia extra de cobre, soporte/ménsulas especiales o maniobras en alturas mayores a 3 metros.'
WHERE title = 'Instalacion de minisplit' AND includes_description IS NULL;

UPDATE service_offerings
SET includes_description = 'Desmontaje del calentador anterior, colocacion del nuevo equipo en la misma ubicacion, conexion a tomas existentes de agua y gas y prueba de encendido.',
    excludes_description = 'Calentador nuevo, mangueras flexibles de cobre/acero, valvulas de paso nuevas o modificacion de la linea de gas o hidraulica.'
WHERE title = 'Instalacion de calentador de agua' AND includes_description IS NULL;

UPDATE service_offerings
SET includes_description = 'Diagnostico de la fuga, mano de obra por hora y sellado/ajuste en conexiones visibles.',
    excludes_description = 'Refacciones, tramos de tuberia nueva, demolicion de muro/azulejo o resane de acabados.'
WHERE title = 'Reparacion de fugas de agua' AND includes_description IS NULL;

-- Checklist preventivo de preguntas dinamicas por categoria
UPDATE categories SET intake_fields_json = '[
  {"id":"serviceKind","label":"Tipo de servicio requerido","type":"SELECT","options":["Instalacion de equipo nuevo","Desinstalacion y reinstalacion","Mantenimiento / limpieza","Reparacion / revision","Otro"]},
  {"id":"electricalReady","label":"¿Ya cuentas con preparacion electrica (cableado y pastilla termica dedicada) junto a donde ira el equipo?","type":"SELECT","options":["Si, ya esta lista junto al punto de instalacion","No, requiero que el tecnico la cotice e instale","No estoy seguro, necesito que el tecnico lo revise en sitio"]},
  {"id":"installLocation","label":"¿Donde se instalara la unidad exterior (compresor)?","type":"SELECT","options":["Planta baja / patio","Segundo piso / balcon","Azotea","Fachada en altura (requiere escalera larga)"]}
]' WHERE slug = 'aire-acondicionado' AND intake_fields_json IS NULL;

UPDATE categories SET intake_fields_json = '[
  {"id":"workType","label":"Tipo de trabajo de albanileria","type":"SELECT","options":["Construccion de muro o firme","Aplanado / repellado","Colocacion de piso o azulejo","Reparacion de humedad o grietas","Demolicion y retiro de escombro","Otro"]},
  {"id":"materialsProvided","label":"¿Quien proporciona los materiales de construccion?","type":"SELECT","options":["Ya cuento con el material en el domicilio","Deseo que el prestador cotice mano de obra + material","Necesito que el prestador evalue primero en una visita"]},
  {"id":"accessLevel","label":"Acceso al area de trabajo","type":"SELECT","options":["Planta baja con acceso directo","Piso superior por escaleras","Piso superior con elevador de carga"]}
]' WHERE slug = 'albanileria' AND intake_fields_json IS NULL;

UPDATE categories SET intake_fields_json = '[
  {"id":"issueType","label":"Trabajo electrico requerido","type":"SELECT","options":["Instalacion de centro de carga / pastillas","Cableado nuevo para equipo pesado (minisplit, bomba, estufa)","Corto circuito / falla electrica","Instalacion de contactos, apagadores o lamparas","Otro"]},
  {"id":"hasMaterial","label":"¿Ya cuentas con el material electrico (cable, pastillas, contactos)?","type":"SELECT","options":["Si, ya tengo todo el material","No, deseo que el prestador lo incluya / cotice","No estoy seguro que calibre o piezas necesito"]}
]' WHERE slug = 'electricidad' AND intake_fields_json IS NULL;
