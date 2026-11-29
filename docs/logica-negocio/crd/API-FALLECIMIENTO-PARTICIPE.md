# API del fallecimiento del partícipe

Diseño aprobado: `DISENO-FALLECIMIENTO-PARTICIPE.md`. Rama `omen1-fallecimiento`. Propiedades, todas apagadas:

| Propiedad | Para qué |
|---|---|
| `saa.crd.accionFallecimiento` | Registrar el fallecimiento, su previa y el control de cierre de la devolución. Apagada: las rutas responden 409 `ACCION_NO_HABILITADA` y la devolución no agrega avisos. |
| `saa.crd.sepelioUnico` | `/rvsg` no deja registrar una segunda recepción vigente del mismo fallecido (409 `SEPELIO_YA_REGISTRADO`). Apagada: como hoy. |
| `saa.crd.fallecimiento.congelarPrestamos` | El congelamiento de interés y mora a la fecha del deceso (§2). **Pendiente de programar**; ver «Congelamiento». |
| `saa.crd.fallecimiento.limiteCondonacion` | Monto hasta el que se condona sin decisión escrita (§1.2, pendiente). |

## Antes del EAR
- **`sql/432_SEMILLA_TIPOS_ADJUNTO_FALLECIMIENTO.sql`** (no ejecutado): los tipos de adjunto «ACTA DE DEFUNCION» y «DECISION DE CONDONACION». Sin ellos, registrar el fallecimiento responde `TIPO_ADJUNTO_NO_CONFIGURADO`.
- **`sql/433`** (DDL de `CRD.PRST.PRSTFCCG`, la fecha de congelamiento): **corre ANTES del EAR, como el 427**, porque al mapear la columna Hibernate la incluye en todo `SELECT` de `PRST`. Aditivo: columna nula.

## Registrar el fallecimiento (§1.1)
- `GET /rest/entd/{id}/previaFallecimiento?fechaDeceso=yyyy-MM-dd` (solo lectura; por defecto hoy): `{estadoActual, puede, motivo, prestamosVivos:[{idPrestamo, idAsoprep, producto, estado, capital, interes, mora, desgravamen, seguroIncendio, total}], totalDeudaAlDeceso, aportes:[{nombre, saldo, clase: CESANTIA|JUBILACION|RENDIMIENTO|POR_ENTREGAR|OTRO}], beneficiarios:[{nombre, porcentaje}], sepelioRegistrado, advertencias}`. Advierte si no hay beneficiarios activos en `CBBP` (la devolución los exige), si tiene préstamos vivos o si ya tiene sepelio.
- `POST /rest/entd/{id}/registrarFallecimiento` (multipart: `archivo` = acta de defunción, `archivoNombre`, `fechaDeceso`, `causa`, `observaciones`, `usuario`). Desde 1, 2, 4, 6, 7, 8 o 9 → **5 CESANTE_FALLECIDO**; no desde 3 ni desde 5 (409 `ESTADO_NO_PERMITE` / `YA_FALLECIDO`). 400 `DOCUMENTO_OBLIGATORIO`, `FECHA_INVALIDA` (falta o futura), `EXTENSION_NO_PERMITIDA`, `ARCHIVO_VACIO`, `ARCHIVO_MUY_GRANDE`. Una transacción: estado 5 (`ENTD`), `PRTCFCHF` (fecha) y `PRTCCSFL` (causa) en la última ficha, adjunto `ADJN` y bitácora en `CMNT`. Con el estado 5 la generación Petro lo excluye sin código nuevo (solo toma 1 y 8).

## Sepelio único (§1.4)
Con `saa.crd.sepelioUnico` encendida, `POST /rest/rvsg` rechaza con 409 `SEPELIO_YA_REGISTRADO` si el partícipe ya tiene una recepción REGISTRADA o APROBADA; anular la anterior libera. La anulación sigue como está.

## Control de la devolución (§1.5)
Con `saa.crd.accionFallecimiento` encendida, `POST /rest/dvap/registrarParaBeneficiarios` agrega `advertencias` (se omite cuando está vacío) a cada resultado si, después de la devolución, queda saldo en el valor por entregar (tipo 27) o en la cuenta individual salvo los **rendimientos** (tipos 12 y 24, que se quedan), o si el fallecido aún tiene préstamos vivos. **Advierte y no rechaza** (propuesta del BE): la devolución se registra por detalle y puede hacerse en pasos; un rechazo bloquearía una devolución parcial legítima.

## Congelamiento (§2): propuesta aprobada, por programar
Una columna `PRSTFCCG` y cuatro puntos que leen la MISMA fecha efectiva (un solo helper Java y una sola expresión SQL; en plazo vencido manda la más temprana; el corte histórico solo la aplica si `PRSTFCCG ≤ corte`): la mora (`calcularMoraCuota`/`moraDeCuota` y `moraBruta`), el interés de las cuotas posteriores al deceso (`condonado(corte)` y la provisión ⑦, como D25), y los estados (las cuotas posteriores no pasan a EN_MORA).
**El interés corrido de la cuota en curso** (entre su último vencimiento y el deceso) **no lo devenga el cierre**: entra por la precancelación a la fecha del deceso al aplicar el desgravamen (`calcularDesgloseConceptos(idPrestamo, fechaDeceso)` = capital + interés hasta esa fecha), igual que cualquier precancelación.

## Pruebas
`tools/pruebas/correr-pruebas-fallecimiento.sh` (reglas: orígenes, fecha, acta, sepelio único, control de cierre). Sin prueba automática del REST ni de las transacciones (necesitan base).
