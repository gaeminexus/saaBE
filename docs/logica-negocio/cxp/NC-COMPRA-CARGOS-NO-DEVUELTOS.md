# CXP: nota de crédito de compra con un cargo que no se devuelve (laptop2, 2026-12-29)

Equipo `lap-saa-2`. El usuario aprobó la corrección el 2026-12-29.

## El caso

Una aseguradora emite una NC por la cancelación de una póliza. El SRI la autorizó.

| Detalle del XML | `precioTotalSinImpuesto` | IVA | En la póliza |
|---|---|---|---|
| Prima | 5.730,37 | 859,56 | −5.730,37: se devuelve |
| Super de Compañías | 200,56 | 30,08 | −200,56: se devuelve |
| Seguro social campesino | 28,65 | 4,30 | −28,65: se devuelve |
| Derecho de emisión | 0,45 | 0,07 | **+0,45: se cobra, no se devuelve** |
| **Suma de los detalles** | **5.960,03** | **894,01** | |
| **Cabecera** | `totalSinImpuestos` **5.959,13** | `valor` **893,87** | `valorModificacion` **6.853,00** |

El XML del SRI no admite valores negativos. Por eso el emisor escribe el cargo como una línea positiva y la cabecera
lo resta. La cabecera es la que manda: 5.959,13 + 893,87 = 6.853,00, y 5.730,37 + 200,56 + 28,65 − 0,45 = 5.959,13.

**Error hoy:** `generarAsientoNotaCreditoCompra` (`AsientoContableServiceImpl` l.~3324) suma todos los detalles en el
HABER de gasto. El IVA ya sale de la cabecera (`distribuirIvaCabecera`). El HABER suma 6.853,90 contra un DEBE de
6.853,00. La diferencia de 0,90 (dos veces el cargo) supera `TOLERANCIA_MAXIMA_REDONDEO_SRI` (0,50) y el documento no
se puede registrar.

**Defecto aparte, el mensaje:** l.~3471 llama a `agregarDiferenciaRedondeoSri(lineas, totalHaber, importeTotalNc, …)`
con los argumentos cruzados a propósito, pero el texto dice «el importeTotal ($6853.90) difiere de la suma
contabilizada ($6853.00)». Los valores quedan al revés: el importeTotal del XML es 6.853,00.

## Asiento correcto del caso

| Cuenta | Debe | Haber |
|---|---|---|
| CxP proveedor | 6.853,00 | |
| Gasto (cuenta del grupo de cada detalle), neto | | 5.959,58 − 0,45 |
| IVA crédito tributario (de la cabecera) | | 893,87 |

Si el cargo va a la **misma cuenta** que los demás detalles, se resta de esa cuenta: HABER 5.959,13 y no hay una línea
aparte. Si va a **otra cuenta**, queda una línea al DEBE de 0,45 en esa cuenta.

## La regla

1. **Clase pura nueva**, `com.saa.ejb.cnt.util.ReglaCargosNotaCreditoCompra`, sin servidor ni JPA.
   - **Entrada:**
     - la lista de detalles, cada uno con subtotal e IVA (el IVA puede ser null);
     - la base de la cabecera = `redondear2(total − vIVA)`; si `vIVA` es null, la base = `total`;
     - el IVA de la cabecera (puede ser null).
   - **Trabaja en centavos enteros** (`Math.round(x * 100)`) para no comparar `double`.
   - `dif = Σ subtotal de los detalles − base de la cabecera`.
     - Si `dif ≤ 0`, devuelve un conjunto vacío y el comportamiento sigue como hoy.
     - Si `dif > 0`, busca los subconjuntos S de detalles con `2 × Σ subtotal(S) == dif`, exacto en centavos.
       Si la cabecera trae IVA y los detalles de S lo tienen, además
       `Σ IVA de los detalles − 2 × Σ IVA(S) == IVA de la cabecera`, con una tolerancia de 1 centavo por redondeo.
     - **Exactamente un S** → lo devuelve: esos detalles son cargos.
     - **Ninguno o más de uno** → devuelve `null`: no se puede saber cuál es el cargo y sigue el error de hoy.
   - Si hay más de 16 detalles, no busca y devuelve `null`.
2. **En `generarAsientoNotaCreditoCompra`**, solo en la rama de factura normal (la de intermediario no cambia):
   - llama a la regla antes de armar `baseCuenta`;
   - los detalles de S entran en `baseCuenta` y en `baseSinProducto` **con signo negativo**. Con un cargo sin
     producto, el reparto proporcional ya existente le aplica el signo negativo;
   - al armar las líneas de gasto: un valor neto **positivo** va al HABER con la descripción **exacta**
     «NC Compra reverso gasto», que no se cambia porque la usa `CargaHistoricaDocumentoServiceImpl`. Un valor
     neto **negativo** va al DEBE por su valor absoluto, con la descripción «NC Compra cargo no devuelto». Un
     valor 0 no genera línea;
   - el cuadre contra el importeTotal (l.~3469) usa `Σ HABER − Σ DEBE de los cargos` en lugar de `Σ HABER`. El
     DEBE del proveedor no cuenta;
   - registra con `System.out.println` qué detalles se tomaron como cargo y por cuánto.
3. **El mensaje de `agregarDiferenciaRedondeoSri`:** en la NC tiene que decir el importeTotal del XML (6.853,00) y
   la suma de las líneas (6.853,90) en su lugar. El mensaje de la factura no cambia. Se puede resolver con un
   parámetro o con una sobrecarga, lo que sea más simple.
4. **No cambian:**
   - la factura de compra ni la nota de débito;
   - el IVA, que sigue saliendo de la cabecera;
   - la tolerancia de 0,50;
   - la NC de intermediario;
   - las NC que ya cuadran: con `dif ≤ 0` o S vacío, el asiento sale igual que hoy, byte por byte.

## Pruebas

`tools/pruebas/correr-pruebas-cargosncompra.sh`, siguiendo el modelo de los otros scripts de esa carpeta.
- **El caso de la tabla** → S = {derecho de emisión}.
- **Una NC que cuadra** → S vacío.
- **Diferencia de 0,90 sin ninguna línea de 0,45** → null.
- **Dos líneas de 0,45 con una diferencia de 0,90** → null, porque es ambiguo.
- **Dos cargos, 0,45 y 1,00, con una diferencia de 2,90** → S = {los dos}.
- **IVA que no cuadra con el S encontrado** → null.
- **Cabecera sin IVA (null)** → solo se valida la base.
- **Más de 16 detalles** → null.

## Verificación que reporta el backend, leyendo el código, sin cambiarlo

- Cuando el registro falla por este error, ¿la NC queda grabada a medias en CXP, o la transacción se revierte?
- ¿Se puede volver a pulsar «Registrar» en la bandeja de documentos del SRI y reintentar sin cargar el XML de nuevo?

## Despliegue

Sin SQL. Va en el próximo EAR. Después del despliegue, contabilidad vuelve a registrar la NC 001-004-000082614 desde
la bandeja.

Hay una tarea después: el proveedor va a depositar el valor de la NC. Ese depósito se registra en **CXP → Pagos →
«Devolución Saldo a Favor»**, en la sección de notas de crédito.
