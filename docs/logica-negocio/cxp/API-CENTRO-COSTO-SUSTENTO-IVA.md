# CXP: sustento tributario (ATS Tabla 5) y cuenta del IVA por centro de costo

Contrato para el FE. Script DDL: `crd/sql/440_DDL_CXP_CENTRO_COSTO_SUSTENTO_IVA.sql` (va ANTES del EAR).
Tablas nuevas `CNT.CCSS` y `CNT.CCIV` y una columna de centro de costo en las cabeceras `PGS.FCTC/NTCC/NTDC/LQCC`.

## Propiedades de sistema (apagadas por defecto)

| Propiedad | Efecto encendida |
|---|---|
| `saa.cxp.sustentoPorCentroCosto` | El centro viaja en la cabecera del documento y, si el centro tiene códigos de sustento configurados, el sustento debe ser uno de ellos. |
| `saa.cxp.ivaPorCentroCosto` | Si el centro + tarifa tienen cuenta (CNT.CCIV), el IVA va a esa cuenta; si no, a la de PGS.TSRI tabla 17 como hoy. |

Apagadas, todo se comporta como antes. Centro sin códigos configurados = comportamiento de hoy (sustento automático).
`GET /rest/cnct/activas` → `{"sustentoPorCentro": true|false, "ivaPorCentro": true|false}`: la pantalla muestra u oculta el selector de sustento con eso.

## 1. Registrar documentos: dos campos nuevos en la cabecera

El centro de costo ya viajaba como `idCentroCosto` (N-8 b2). Se agrega **`codigoSustento`** (string de 2 dígitos, opcional) en los mismos puntos:

| Endpoint | Dónde va |
|---|---|
| `POST /rest/carga-documentos/registrarBD/{idDocumentoCxp}` (factura, NC, ND, liquidación, reembolso: todos los tipos de DocumentoCxp) | body JSON: `"idCentroCosto": 12, "codigoSustento": "06"` |
| `POST /rest/carga-documentos/crearProductosYRegistrar/{idDocumentoCxp}` | igual |
| `POST /rest/fctc/manual` (nota de venta manual) | `idCentroCosto` y `codigoSustento` en el body `SolicitudNotaVentaCompra` |
| Registro por lote (`registrarLote`) | solo `idCentroCosto` (sin elegir sustento: ver abajo) |

(Las rutas son las de los `@Path` actuales de `ProcesoCargaDocumentosRest` y `FacturaCompraRest`; no cambian.)

**Reglas con `saa.cxp.sustentoPorCentroCosto` encendida** (el BE valida ANTES de registrar nada y responde **400** con texto que empieza `CENTRO_COSTO_SUSTENTO:`):

1. Centro **con** códigos configurados y sin `codigoSustento` → 400 «El centro de costo exige escoger el sustento tributario entre [..]».
2. Centro con códigos y `codigoSustento` fuera de la lista → 400.
3. Centro sin códigos: `codigoSustento` es opcional; si viene debe ser un código vigente del catálogo (TSRI tabla 703). Si no viene, sustento automático como hoy.
4. Sin centro (`idCentroCosto` nulo): como hoy (el centro es obligatorio solo si `saa.cxp.centroCostoObligatorio` está encendida).
5. **Lote**: no escoge sustento. Si el centro tiene códigos, se usa el automático cuando está dentro de la lista; si no, el documento queda **sin sustento (pendiente)** y se corrige con `PUT /rest/{fctc|lqcc|ntcc|ntdc}/sustento/{id}`.

El sustento guardado es el que usa el ATS (`GeneradorAtsServiceImpl` toma el guardado y solo calcula si está vacío; no se tocó).

### Notas de crédito, de débito, liquidación, reembolso
- Llevan su propio `idCentroCosto` y `codigoSustento` en el mismo registro (el DocumentoCxp que se registra es el de la NC/ND/LQ).
- **Decisión:** si no se escoge centro en una NC o ND, **hereda el de la factura que afectan** (misma empresa, mismo proveedor, mismo número en `numDocModificado`), solo cuando la factura ya tiene centro. Si no se halla, queda sin centro. La liquidación no hereda (no afecta ninguna factura).
- El reembolso usa el centro y el sustento de su factura contenedora.

## 2. Sustentos permitidos para un centro

`GET /rest/cnct/sustentosPermitidos/{idCentroCosto}?conIva=true`

```json
{
  "idCentroCosto": 12,
  "activa": true,
  "restringe": true,
  "sustentos": [ {"codigo": "01", "nombre": "Crédito tributario para declaración de IVA..."}, {"codigo": "06", "nombre": "..."} ],
  "automatico": "01",
  "sugerido": "01"
}
```

- `restringe=false` → el centro no tiene códigos: `sustentos` trae el catálogo completo vigente; el usuario puede dejarlo en automático.
- `restringe=true` → solo los permitidos y **hay que escoger uno**.
- `sugerido` = el automático si está dentro de la lista (preseleccionarlo); `null` si queda fuera.
- `automatico` aquí es la regla base (IVA + centro con crédito, rubro 251). La excepción por grupo de producto (activo fijo, inventario, reembolso) necesita las líneas del documento y no entra en este GET.
- `conIva=false` para un documento sin IVA (el automático es `02`).

## 3. Configuración por centro (CRUD) — `/rest/cnct`

Sustentos permitidos (`CNT.CCSS`):
- `GET /rest/cnct/sustentos/{idCentroCosto}` → `[ {"codigo":1,"idCentroCosto":12,"codigoSustento":"01","estado":1} ]`
- `POST /rest/cnct/sustentos` body `{"idCentroCosto":12,"codigoSustento":"06","estado":1}` (con `codigo` actualiza; sin él crea). 400 si el centro no existe, el código no es vigente o ya está configurado.
- `DELETE /rest/cnct/sustentos/{id}` → `{"eliminado":true}`

Cuenta del IVA por tarifa (`CNT.CCIV`):
- `GET /rest/cnct/iva/{idCentroCosto}` → `[ {"codigo":1,"idCentroCosto":12,"codigoIva":"4","idPlanCuenta":345,"estado":1} ]`
- `POST /rest/cnct/iva` body `{"idCentroCosto":12,"codigoIva":"4","idPlanCuenta":345,"estado":1}`. `codigoIva` es el código de la tabla 17 del SRI (el mismo que `PGS.TSRI.CODIGO` con `LSRI.TABLA='17'`). 400 si falta algo, no existe el centro o la cuenta, o ya hay cuenta para esa tarifa.
- `DELETE /rest/cnct/iva/{id}`

Con `saa.cxp.ivaPorCentroCosto` encendida: si para el centro del documento (el de la cabecera o, si no tiene, el del registro en curso) y la tarifa hay cuenta activa, el IVA va a ella; si no, a la de `PGS.TSRI` tabla 17. Aplica a factura, nota de venta manual, reembolso, NC, ND y liquidación (los seis cálculos de IVA del asiento).

## 4. Qué se guarda y qué se ve

- Cabecera (`FacturaCompra`, `NotaCreditoCompra`, `NotaDebitoCompra`, `LiquidacionCompraCompra`): campo nuevo **`idCentroCosto`** (Long, nulo hasta que las propiedades se enciendan y se registre). Aparece en los GET de siempre; las entidades se serializan directo.
- Lo ya registrado no cambia (columna nula).
- **Centro en las líneas del asiento (DTAS.CNCSCDGO): ya existía** (N-8 b: se aplica a las líneas cuya cuenta maneja centro de costo); no se tocó.
- Con centro en la cabecera, `evaluarSustento` usa ese centro y no el de las líneas del asiento.

## 5. Despliegue
1. Correr `crd/sql/440` (antes del EAR: las cuatro cabeceras mapean la columna nueva aunque las propiedades estén apagadas).
2. Desplegar el EAR (propiedades apagadas: nada cambia).
3. Contabilidad carga la configuración por centro (`/rest/cnct` o INSERT) y se encienden `saa.cxp.sustentoPorCentroCosto` y/o `saa.cxp.ivaPorCentroCosto`.
