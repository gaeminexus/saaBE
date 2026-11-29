# N-8 — SRI: sustento tributario, centro de costo obligatorio y sustento del XML de retención

**Equipo 2 (`omen-saa-2`), 2026-11-28.** Pedido del líder (`AUDITORIA-CONTROLES-VERSION-PRODUCCION.md` §3.2 N-8,
filas A19, G01 y G03; D-126, C37). Base `origin/ear/siguiente`. Rama BE `omen2-n8` (y FE si el ítem 0 lo pide). Lo
integra `omen-saa-1-arb`.

Todo lo que cambia el resultado va apagado por propiedad, por regla del integrador.

## a) Compra con IVA y sin centro de costo → sustento 02 (G01)
**Hoy** (`cxp/serviceImpl/SustentoTributarioServiceImpl.evaluar` ~l.192-197): si la compra tiene IVA y su asiento no
tiene centro de costo, sale **01** (crédito tributario), con un aviso. Así se toma crédito de IVA sin derecho: D-126
solo lo da a los centros con crédito (arriendos).

**Con `saa.sri.sustentoSinCentroCosto02=true`** (default false): en ese mismo caso sale **02** (costo o gasto). La
regla nueva es `REGLA_IVA_SIN_CENTRO_02`. El aviso sigue, con el texto cambiado a «se aplicó 02 por no tener centro».
Si falta el rubro de centros con crédito (`REGLA_IVA_SIN_PARAMETRO`), queda como hoy.

## b) Centro de costo obligatorio en compras y gastos (A19)
**Hoy** solo el cargador histórico lo exige (`CargaHistoricaDocumentoServiceImpl.cargarCompra` ~l.393). La factura de
compra, la carga de documentos y el asiento manual no lo exigen.

**Con `saa.cxp.centroCostoObligatorio=true`** (default false):
- **Factura de compra** (`FacturaCompraServiceImpl`, y `ProcesoCargaDocumentosServiceImpl` cuando contabiliza una
  compra): no se contabiliza si las líneas de gasto o costo de su asiento no tienen centro de costo. Responde 400 con
  `CENTRO_COSTO_OBLIGATORIO: <documento>: N linea(s) de gasto sin centro de costo`.
- **Asiento manual** (`cnt`): la misma regla en las líneas de cuentas de gasto. ⚠ `AsientoContableServiceImpl` es
  `cnt` y lo comparte `omen-saa-1`. Antes de tocarlo, el ítem 0 dice exactamente dónde y le avisamos al integrador. Si
  prefiere, la regla queda en un helper nuestro y él la engancha.

### ÍTEM 0, medición antes de programar
- **Dónde vive el centro de costo:** en las líneas del asiento (`DTAS`, como sugiere `centrosDelAsiento`) o en la
  factura. ¿Quién lo pone? ¿El FE lo manda por línea, o sale de una plantilla?
- **Qué es una «línea de gasto o costo»:** cómo distingue hoy el sistema una cuenta de gasto (raíz del plan, naturaleza
  o tipo de cuenta). Copiar el criterio que ya exista (por ejemplo, el del cargador histórico) y no inventar uno.
- Si las pantallas de registro de compras del FE y del asiento manual **ya tienen** el campo de centro de costo por
  línea. Si no lo tienen, hace falta FE, y se dice cuál pantalla.
- `AsientoContableServiceImpl`: el punto exacto donde iría la regla, y si hay cambios de otro equipo en ese archivo en
  `ear/siguiente`.

## c) El XML de retención toma el sustento de la factura (G03)
**Hoy** (`cxc/serviceImpl/RetencionV2ServiceImpl.generarXMLContentRetencionV2` ~l.433):
`writeElement(writer, "codSustento", "02", 6)`, con el valor **fijo**. Una retención de arriendos declara sustento 02
aunque la compra sea 01.

**Con `saa.sri.retencionSustentoDeLaFactura=true`** (default false): `codSustento` sale del **sustento guardado del
documento sustento**. Es el mismo valor que `SustentoTributarioServiceImpl` le grabó a la compra (`sustentoGuardado`):
hay que medir la columna en FCTC, LQCC, etc. Se agrega a la consulta que arma `doc[]`. Si es nulo, se usa `02`, como
hoy, y se escribe en el log.
- **Solo el XML nuevo.** Las retenciones ya autorizadas no se tocan.

## Pruebas
- **Sin framework:** la decisión de sustento con y sin centro, con y sin IVA.
- **Del líder, en su copia (las tres propiedades en true):**
  - una factura de arriendos con IVA da una retención con `codSustento` 01;
  - una factura sin centro de costo se rechaza con `CENTRO_COSTO_OBLIGATORIO`;
  - una compra con IVA sin centro, con solo `sustentoSinCentroCosto02`, da 02.
  - Con las propiedades en false, todo queda igual.
- `mvn -o -q compile`.
- **Propiedades nuevas para la lista del pase:** `saa.sri.sustentoSinCentroCosto02`, `saa.cxp.centroCostoObligatorio` y
  `saa.sri.retencionSustentoDeLaFactura`, todas con default false.
