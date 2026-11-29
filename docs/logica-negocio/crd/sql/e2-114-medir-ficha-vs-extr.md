# e2-114 — Ficha (ENTD/PRTC) contra EXTR: qué cambia en la G41 y la G45 con el L-5

**Equipo 2, 2026-11-28.** Solo lectura. `.sql` puros. **Sin cédulas ni nombres**: solo valores de catálogo y
conteos. Lo pide `rpr/L5-FUENTE-UNICA-G41-G45.md` §3 y la auditoría del líder §5.4.

## 1. Valores distintos de género en EXTR

```sql
SELECT NVL(UPPER(TRIM(EXTRGNRO)), '(nulo)') AS genero_extr, COUNT(*) AS cantidad
  FROM CRD.EXTR
 GROUP BY NVL(UPPER(TRIM(EXTRGNRO)), '(nulo)')
 ORDER BY 2 DESC;
```

Lo que interesa son los valores que empiezan con `M`: hoy la G45 los manda como **F**.

## 2. Valores de sexo en la ficha

```sql
SELECT NVL(ENTDSEXO, '(nulo)') AS sexo_ficha, COUNT(*) AS cantidad
  FROM CRD.ENTD
 GROUP BY NVL(ENTDSEXO, '(nulo)')
 ORDER BY 2 DESC;
```

## 3. Ficha contra EXTR (por la cédula trimeada), solo conteos

```sql
SELECT COUNT(*) AS con_ficha_y_extr,
       SUM(CASE WHEN e.ENTDSEXO IS NOT NULL AND x.EXTRGNRO IS NOT NULL
                 AND e.ENTDSEXO <> CASE WHEN UPPER(TRIM(x.EXTRGNRO)) LIKE 'H%' OR UPPER(TRIM(x.EXTRGNRO)) = 'M'
                                          OR UPPER(TRIM(x.EXTRGNRO)) LIKE 'MASC%' THEN 'M'
                                        WHEN UPPER(TRIM(x.EXTRGNRO)) LIKE 'MUJ%' OR UPPER(TRIM(x.EXTRGNRO)) = 'F'
                                          OR UPPER(TRIM(x.EXTRGNRO)) LIKE 'FEM%' THEN 'F' END
                THEN 1 ELSE 0 END)                                     AS genero_distinto,
       SUM(CASE WHEN e.ENTDSEXO IS NOT NULL AND x.EXTRGNRO IS NULL THEN 1 ELSE 0 END) AS genero_solo_en_ficha,
       SUM(CASE WHEN e.ENTDSEXO IS NULL AND x.EXTRGNRO IS NOT NULL THEN 1 ELSE 0 END) AS genero_solo_en_extr,
       SUM(CASE WHEN e.ESCVCDGO IS NOT NULL AND x.EXTRESCV IS NULL THEN 1 ELSE 0 END) AS est_civil_solo_en_ficha,
       SUM(CASE WHEN e.ESCVCDGO IS NULL AND x.EXTRESCV IS NOT NULL THEN 1 ELSE 0 END) AS est_civil_solo_en_extr,
       SUM(CASE WHEN e.ENTDFCNC IS NOT NULL AND x.EXTRFCNC IS NULL THEN 1 ELSE 0 END) AS fnac_solo_en_ficha,
       SUM(CASE WHEN e.ENTDFCNC IS NULL AND x.EXTRFCNC IS NOT NULL THEN 1 ELSE 0 END) AS fnac_solo_en_extr
  FROM CRD.ENTD e
  JOIN CRD.EXTR x ON TRIM(x.EXTRCDLA) = TRIM(e.ENTDNMID);
```

```sql
-- Estado civil: nombre del catálogo de la ficha contra el texto de EXTR (para ver si la traducción coincide).
SELECT c.ESCVNMBR AS estado_civil_ficha, UPPER(TRIM(x.EXTRESCV)) AS estado_civil_extr, COUNT(*) AS cantidad
  FROM CRD.ENTD e
  JOIN CRD.EXTR x ON TRIM(x.EXTRCDLA) = TRIM(e.ENTDNMID)
  LEFT JOIN CRD.ESCV c ON c.ESCVCDGO = e.ESCVCDGO
 GROUP BY c.ESCVNMBR, UPPER(TRIM(x.EXTRESCV))
 ORDER BY 3 DESC;
```

> Si `CRD.ESCV` o `ESCVNMBR` no se llaman así, la consulta falla con ORA-00942/00904. Es solo esa: hay que
> avisar al árbitro, que corrige el nombre contra la entidad `EstadoCivil`. Las demás valen.

## 4. Partícipes sin fecha de ingreso al fondo y con aportes (los que llena el D-152)

```sql
SELECT COUNT(DISTINCT p.ENTDCDGO) AS sin_prtcfcif_con_aportes
  FROM CRD.PRTC p
 WHERE p.PRTCFCIF IS NULL
   AND EXISTS (SELECT 1 FROM CRD.APRT a WHERE a.ENTDCDGO = p.ENTDCDGO);
```

## Lo que hay que mandar de vuelta
Las salidas de los cuatro bloques. El 3 dice cuántas filas de la G41 y la G45 de julio cambian con el L-5: con
esa cifra el líder distingue los «casos corregidos» de una regresión.
