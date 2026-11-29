# API del fallecimiento del partícipe

Diseño aprobado: `DISENO-FALLECIMIENTO-PARTICIPE.md`. Rama `omen1-fallecimiento`. Propiedades, todas apagadas:

| Propiedad | Para qué |
|---|---|
| `saa.crd.accionFallecimiento` | Registrar el fallecimiento, su previa y el control de cierre de la devolución. Apagada: las rutas responden 409 `ACCION_NO_HABILITADA` y la devolución no agrega avisos. |
| `saa.crd.sepelioUnico` | `/rvsg` no deja registrar una segunda recepción vigente del mismo fallecido (409 `SEPELIO_YA_REGISTRADO`). Apagada: como hoy. |
| `saa.crd.fallecimiento.congelarPrestamos` | El congelamiento de interés y mora a la fecha del deceso (§2); ver «Congelamiento». |
| `saa.crd.fallecimiento.limiteCondonacion` | Monto hasta el que se condona sin decisión escrita (§1.2, pendiente). |

## Antes del EAR
- **`sql/432_SEMILLA_TIPOS_ADJUNTO_FALLECIMIENTO.sql`** (no ejecutado): los tipos de adjunto «ACTA DE DEFUNCION» y «DECISION DE CONDONACION». Sin ellos, registrar el fallecimiento responde `TIPO_ADJUNTO_NO_CONFIGURADO`.
- **`sql/433`** (DDL de `CRD.PRST.PRSTFCCG`, la fecha de congelamiento): **corre ANTES del EAR, como el 427**, porque al mapear la columna Hibernate la incluye en todo `SELECT` de `PRST`. Aditivo: columna nula.

## Registrar el fallecimiento (§1.1)
- `GET /rest/entd/{id}/previaFallecimiento?fechaDeceso=yyyy-MM-dd` (solo lectura; por defecto hoy): `{estadoActual, puede, motivo, prestamosVivos:[{idPrestamo, idAsoprep, producto, estado, capital, interes, mora, desgravamen, seguroIncendio, total}], totalDeudaAlDeceso, aportes:[{nombre, saldo, clase: CESANTIA|JUBILACION|RENDIMIENTO|POR_ENTREGAR|OTRO}], beneficiarios:[{nombre, porcentaje}], sepelioRegistrado, advertencias}`. Advierte si no hay beneficiarios activos en `CBBP` (la devolución los exige), si tiene préstamos vivos o si ya tiene sepelio.
- `POST /rest/entd/{id}/registrarFallecimiento` (multipart: `archivo` = acta de defunción, `archivoNombre`, `fechaDeceso`, `causa`, `observaciones`, `usuario`). Desde 1, 2, 4, 6, 7, 8 o 9 → **5 CESANTE_FALLECIDO**; no desde 3 ni desde 5 (409 `ESTADO_NO_PERMITE` / `YA_FALLECIDO`). 400 `DOCUMENTO_OBLIGATORIO`, `FECHA_INVALIDA` (falta o futura), `EXTENSION_NO_PERMITIDA`, `ARCHIVO_VACIO`, `ARCHIVO_MUY_GRANDE`. Una transacción: estado 5 (`ENTD`), `PRTCFCHF` (fecha) y `PRTCCSFL` (causa) en la última ficha, adjunto `ADJN` y bitácora en `CMNT`. Con el estado 5 la generación Petro lo excluye sin código nuevo (solo toma 1 y 8).

## Sepelio único (§1.4)
Con `saa.crd.sepelioUnico` encendida, `POST /rest/rvsg` rechaza con 409 `SEPELIO_YA_REGISTRADO` si el partícipe ya tiene una recepción REGISTRADA o APROBADA **del mismo tipo de aporte** (otro valor de seguro con otro tipo no se bloquea); anular la anterior libera. La anulación sigue como está.

## Control de la devolución (§1.5)
Con `saa.crd.accionFallecimiento` encendida, `POST /rest/dvap/registrarParaBeneficiarios` agrega `advertencias` (se omite cuando está vacío) a cada resultado si, después de la devolución, queda saldo en el valor por entregar (tipo 27) o en la cuenta individual salvo los **rendimientos** (tipos 12 y 24, que se quedan), o si el fallecido aún tiene préstamos vivos. **Advierte y no rechaza** (propuesta del BE): la devolución se registra por detalle y puede hacerse en pasos; un rechazo bloquearía una devolución parcial legítima.

## Congelamiento (§2): `saa.crd.fallecimiento.congelarPrestamos` (apagada)
Una columna y cuatro puntos que leen la **misma fecha efectiva** (`ReglaCongelamientoFallecido`: un helper Java y una expresión SQL). `registrarFallecimiento` escribe `CRD.PRST.PRSTFCCG` (la fecha del deceso) en cada préstamo vivo, **siempre**; solo se **lee** con la propiedad encendida (apagada no cambia ni una línea ejecutada ni un String SQL).
- **Mora, Java:** `ProcesoMoraPrestamoServiceImpl.calcularMoraCuota` y `moraDeCuota` calculan como máximo a la fecha del deceso (lo usan la mora nocturna, la provisión ⑦, los pagos, la precancelación y los memorandos). `calcularMoraPrestamo` trabaja con la fecha efectiva: las cuotas posteriores al deceso no vencen para este cálculo (no pasan a EN_MORA, no arrastran al préstamo a 11, y la mora que ya tuvieran se retira); las vencidas **antes** del deceso quedan como están.
- **Mora, SQL del cierre:** `moraBruta(corte)` y la rama con `inicioDevengo` usan `LEAST(corte, NVL(p.PRSTFCCG, corte))`.
- **Interés:** `condonado(corte)` (④ devengo, C27b) une con `OR` la condición «cuota con vencimiento posterior a `PRSTFCCG`», igual que D25 de plazo vencido: no se persiste, solo no se devenga; la provisión ⑦ (`ProvisionInteresServiceImpl.calcularItems`) repite la regla en Java. En plazo vencido (8) rige la fecha **más temprana** de las dos condonaciones; la mora no se condona en plazo vencido, solo la frena el deceso.
- **Cierre histórico:** un corte anterior al deceso no ve el congelamiento (`LEAST(corte, PRSTFCCG) = corte` y ninguna cuota hasta el corte vence después del deceso): idéntico a hoy.
- **No se toca:** la provisión de **cartera** por banda de días vencidos (el capital sigue vencido y envejece por cuota: ~30 días por mes y una cuota más cada mes hasta que llegue el desgravamen; la decide el contador), ni el capital.
- **El interés corrido de la cuota en curso** (entre su último vencimiento y el deceso) **no lo devenga el cierre**: entra por la **precancelación a la fecha del deceso** al aplicar el desgravamen (`calcularDesgloseConceptos(idPrestamo, fechaDeceso)` = capital + interés hasta esa fecha), igual que cualquier precancelación.

## Pruebas
`tools/pruebas/correr-pruebas-fallecimiento.sh` (orígenes, fecha, acta, sepelio único, control de cierre) y `correr-pruebas-congelamiento.sh` (fecha efectiva, interés condonado, SQL apagado = el mismo String, cierre anterior al deceso = idéntico). Sin prueba automática del REST ni de las transacciones (necesitan base).
