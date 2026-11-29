# L-7 — Integridad del archivo B17 (`B17_OFICIAL` pasa a ERROR)

Equipo omen-saa-1 · 2026-11-28 · lote 35, versión de producción del 30-nov (auditoría §3.1 L-7, fila I24). Base: `ear/siguiente`.

## 1. De dónde sale el archivo que se valida
En esta rama el B17 sale de `EstructuraReporteServiceImpl.generar` sobre `CNT.CRRP` (`POST /esrp/archivo`), no del motor C19b de `main`. `IntegridadB17ServiceImpl.controlIntegridad` llama a **ese mismo `generar`** (`codigoEstructura = B17`, fecha de corte = fin del mes) y valida el **texto del archivo** (`ResultadoEstructura.getContenidoArchivo()`, que arma `ArchivoEstructura.contenido`): cabecera `ESTRUCTURA TAB ENTIDAD TAB dd/MM/aaaa TAB lineas [TAB suma de control]` y una línea `código TAB valor` por renglón. No recalcula por otra vía. Se pide con `preliminar = true` porque al evaluar el candado el mes aún no está cerrado (sin eso `generar` rechaza con REPORTE_MES_NO_CERRADO): el **contenido es el mismo**, solo el nombre del archivo lleva `_PRELIMINAR`.

## 2. Reglas (`ReglaIntegridadB17`, pura)
1. **Líneas**: la cabecera cuenta a sí misma, así que declaradas = líneas de detalle + 1.
2. **Suma de control**: la de la cabecera = suma de los valores de todas las líneas de detalle (como la calcula `CalculadorEstructura`). Sin suma en la cabecera: falla.
3. **Padre = suma de hijas**, salvo el grupo 7 (cuentas de orden, en valor absoluto). Jerarquía del propio archivo: el padre de un código es el **prefijo propio más largo que también es código del archivo**. Tolerancia 0,005.
4. **Ecuación** de enero a noviembre: `activo = pasivo + patrimonio + (ingresos − gastos)`, con los códigos de grupo del **rubro 250** (`GRUPO_ACTIVO/PASIVO/PATRIMONIO/INGRESOS/GASTOS`, sin puntos), los mismos que usa `controlEcuacion` (que mide `activo = pasivo + patrimonio + (ingresos − gastos)` sobre la contabilidad); aquí se mide sobre el archivo. Sin un grupo configurado o sin su renglón en el archivo: falla (no se supone un código). **Diciembre**: no se exige; ADVERTENCIA «regla de la ecuación de cierre (3403 = 5 − 4) pendiente (N-1)».
5. **De enero a noviembre**: 3403, 3404 y 59 en cero (códigos del catálogo B17 de la Superintendencia: excedentes, pérdidas del ejercicio y el renglón 59; no son cuentas de la empresa).
Cada falla sale en **ERROR** con la regla, la cuenta y el valor (hasta 12 en el detalle, con el total dicho). Si el B17 no se puede generar (sin estructura, sin mayorización, sin cuentas asignadas): **ERROR «No se pudo generar el B17»**, nunca OK. Corre en `REQUIRES_NEW` y solo lee; no lanza.

## 3. Verificación contra los B17 reales del cuadre (el mismo código, leyendo los .txt aceptados)
Corrí `ReglaIntegridadB17.validar` sobre los archivos de `cuadreSuper/03-trabajo/meses/*/B17/` (solo conteos y totales del archivo):
- **Sin fallas**: mayo a noviembre de 2025, enero (D-215 aplicado), febrero, marzo y abril de 2026, y **mayo, junio y julio de 2026** (los v9 aceptados). Los 534 renglones, suma de control, padres = hijas y ecuación (grupos 1, 2, 3, 5, 4) cuadran en todos.
- **Diciembre de 2025** (el aceptado y el rechazado): sin fallas, 1 aviso (regla N-1 pendiente).
- **Enero 2026 «antes de D-215»** (`…-antes-d215.txt`): **1 falla**, `Renglón 3403 = 234640.87` por la regla 5 (la aceptación pedida).
- **Agosto, septiembre y octubre de 2026**: 1 falla cada uno, `Renglón 3404 = −406937.35` por la regla 5. **Hallazgo a revisar con el cuadre**: o esos archivos son de una corrida en curso (no los v9 aceptados) o el traslado/regularización de enero a noviembre dejó 3404 con saldo. El control los marcaría ERROR; no los toqué.

## 4. Aceptación del cuadre (NO corre aquí, en la copia)
`GET /prdo/controlCierre/{empresa}/{anio}/{mes}`: mayo, junio y julio 2026 v9 → `B17_OFICIAL` **OK**; enero 2026 con 3403 = 234.640,87 (antes de D-215) → **ERROR** por la regla 5 con el valor; diciembre → ADVERTENCIA con la regla pendiente. El candado C51 lo toma como cualquier control en ERROR (excusable con motivo).

## 5. Archivos
Nuevos: `cnt/service/ReglaIntegridadB17.java`, `IntegridadB17Service.java`, `cnt/serviceImpl/IntegridadB17ServiceImpl.java`, este doc, `src/test/java/com/saa/ejb/cnt/service/ReglaIntegridadB17Pruebas.java` (reglas 1 a 5 sobre líneas sintéticas), `tools/pruebas/correr-pruebas-l7.sh`. Modificado: `ControlCierreServiceImpl` — solo el bloque de `B17_OFICIAL` (que antes era una ADVERTENCIA «Pendiente») y un `@EJB`. Sin DDL.

## 6. No verificado
Nada corrió contra base ni WildFly: la generación real con `estructuraReporteService.generar` y el rubro 250 (que `parametroContableService.valor` devuelva el grupo como `1`, `2`… o con punto; se quitan los puntos) no se ejercitaron; solo las reglas sobre los archivos aceptados. Falta confirmar que el rubro 250 de producción tenga los cinco grupos (si falta uno, la ecuación falla con «sin configurar») y qué son los renglones 3404 de agosto a octubre.
