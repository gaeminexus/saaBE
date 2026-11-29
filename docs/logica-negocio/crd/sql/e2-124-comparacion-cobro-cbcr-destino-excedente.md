# e2-124 — Comparación de un cobro CBCR antes y después del WAR del destino del excedente (solo lectura)

**Equipo 2, 2026-11-29.** Diseño: `crd/P3-E2-DESTINO-EXCEDENTE-CBCR.md` §6, caso 8. **Solo lectura**: no escribe nada,
no lleva `COMMIT`.
- **Para qué:** con `saa.cobros.destinoExcedente` **apagada**, un cobro CBCR procesado con el WAR nuevo tiene que dar
  PGPR, APRT y Σ debe/haber por cuenta **idénticos al centavo** a uno equivalente procesado con el WAR anterior
  (`ear/prod-1130d`). El cuadre corre esto sobre los dos cobros, en la copia, y compara las salidas.
- **Parámetro:** `:cobro` = `CBCRCDGO`. Se corre una vez por cobro.

## 1. Cabecera y líneas
```sql
SELECT 'E2-124.1' AS bloque, c.CBCRCDGO, c.CBCRTPOO, c.CBCRESTD, c.CBCRVLRR, c.CBCRFCHA, c.CBCRFCAF,
       c.CBCRASN1, c.CBCRASRP, c.CBCRASN2
  FROM CRD.CBCR c WHERE c.CBCRCDGO = :cobro;

SELECT 'E2-124.2' AS bloque, d.DCBCCDGO, d.PRSTCDGO, d.TPAPCDGO, d.DCBCVLRR, d.DCBCPRDV, d.EVPRCDGO, d.PGAPCDGO
  FROM CRD.DCBC d WHERE d.CBCRCDGO = :cobro ORDER BY d.DCBCCDGO;
```
Con el WAR nuevo, agregar a la segunda `, d.DCBCTPEX, d.DCBCPGTR, d.DCBCSDVG`: con la propiedad apagada salen **NULL**.

## 2. PGPR del cobro
```sql
SELECT 'E2-124.3' AS bloque, p.PRSTCDGO, p.PGPRNMCT, p.PGPRVLRR, p.PGPRCPPG, p.PGPRINPG, p.PGPRMRPG, p.PGPRINVP,
       p.PGPRDSGR, p.PGPRVLSI, p.PGPRTPOO, p.PGPRESTD, p.PGPRANUL
  FROM CRD.PGPR p
 WHERE p.EVPRCDGO IN (SELECT d.EVPRCDGO FROM CRD.DCBC d WHERE d.CBCRCDGO = :cobro AND d.EVPRCDGO IS NOT NULL)
 ORDER BY p.PRSTCDGO, p.PGPRNMCT;
```

## 3. APRT del cobro
```sql
SELECT 'E2-124.4' AS bloque, a.TPAPCDGO, a.APRTVLRR, a.APRTPRDV, a.APRTIDST, a.APRTTPMV
  FROM CRD.PGAP g JOIN CRD.APRT a ON a.APRTCDGO = g.APRTCDGO
 WHERE g.PGAPCDGO IN (SELECT d.PGAPCDGO FROM CRD.DCBC d WHERE d.CBCRCDGO = :cobro AND d.PGAPCDGO IS NOT NULL)
 ORDER BY a.TPAPCDGO;
```

## 4. Σ debe/haber por cuenta de los tres asientos
```sql
SELECT 'E2-124.5' AS bloque, t.DTASCNTA, ROUND(SUM(NVL(t.DTASDBEE, 0)), 2) AS debe, ROUND(SUM(NVL(t.DTASHBRR, 0)), 2) AS haber
  FROM CNT.DTAS t
 WHERE t.ASNTCDGO IN (SELECT c.CBCRASN1 FROM CRD.CBCR c WHERE c.CBCRCDGO = :cobro
                      UNION SELECT c.CBCRASRP FROM CRD.CBCR c WHERE c.CBCRCDGO = :cobro
                      UNION SELECT c.CBCRASN2 FROM CRD.CBCR c WHERE c.CBCRCDGO = :cobro)
 GROUP BY t.DTASCNTA
 ORDER BY t.DTASCNTA;
```
**Esperado:** con la propiedad apagada, los dos cobros comparados dan las mismas filas en 3, 4 y 5. Con una devolución
(propiedad encendida), el bloque 5 trae además el haber de la línea 61 por el valor devuelto, y la transitoria queda
en `debe = haber`.

## 5. La orden de la devolución (con la propiedad encendida)
```sql
SELECT 'E2-124.6' AS bloque, g.PGTRCDGO, g.PGTRORGN, g.PGTRIDOR, g.PGTRESTD
  FROM PGS.PGTR g
 WHERE g.PGTRORGN = 'CRD_DEVOLUCION_COBRO'
   AND g.PGTRIDOR IN (SELECT d.DCBCCDGO FROM CRD.DCBC d WHERE d.CBCRCDGO = :cobro);
```
Esperado con una devolución: 1 fila. Sin devolución: 0 filas.
