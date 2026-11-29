# e2-119 — Contratos vigentes con una bandera de nómina en nulo (solo lectura)

**Equipo 2, 2026-11-29.** Diseño: `rhh/RRHH-23-BANDERAS-ALTA-CONTRATO.md`.
- Solo lectura, sin nombres ni cédulas: solo conteos.
- Los `.sql` son puros.
- **Vigente** quiere decir `CNTEESTD = 'ACTIVO'` y sin fecha de fin, o con la fecha de fin hoy o más adelante. Como el
  estado lo escribe el servidor, el bloque 2 muestra además la distribución completa por estado.

## Bloque 1 — Por bandera, contratos vigentes
```sql
SELECT 'BLOQUE 1 - vigentes' AS bloque,
       COUNT(*) AS vigentes,
       SUM(CASE WHEN TRIM(CNTEAPRT) IS NULL THEN 1 ELSE 0 END) AS aporta_iess_nulo,
       SUM(CASE WHEN TRIM(CNTEDCMS) IS NULL THEN 1 ELSE 0 END) AS decimo_cuarto_nulo,
       SUM(CASE WHEN TRIM(CNTERTFN) IS NULL THEN 1 ELSE 0 END) AS retiene_fuente_nulo,
       SUM(CASE WHEN TRIM(CNTEAPRT) IS NULL OR TRIM(CNTEDCMS) IS NULL OR TRIM(CNTERTFN) IS NULL THEN 1 ELSE 0 END) AS alguna_nula
  FROM RHH.CNTE
 WHERE CNTEESTD = 'ACTIVO'
   AND (CNTEFCHF IS NULL OR CNTEFCHF >= TRUNC(SYSDATE));
```

## Bloque 2 — Las mismas cuentas por estado, todos los contratos (informativo)
```sql
SELECT 'BLOQUE 2 - por estado' AS bloque, CNTEESTD AS estado,
       COUNT(*) AS contratos,
       SUM(CASE WHEN TRIM(CNTEAPRT) IS NULL THEN 1 ELSE 0 END) AS aporta_iess_nulo,
       SUM(CASE WHEN TRIM(CNTEDCMS) IS NULL THEN 1 ELSE 0 END) AS decimo_cuarto_nulo,
       SUM(CASE WHEN TRIM(CNTERTFN) IS NULL THEN 1 ELSE 0 END) AS retiene_fuente_nulo
  FROM RHH.CNTE
 GROUP BY CNTEESTD
 ORDER BY CNTEESTD;
```

## Bloque 3 — Valores que hay en cada bandera (informativo, para ver si hay algo fuera de S/N)
```sql
SELECT 'BLOQUE 3 - valores' AS bloque, 'CNTEAPRT' AS bandera, NVL(CNTEAPRT, '(nulo)') AS valor, COUNT(*) AS contratos FROM RHH.CNTE GROUP BY CNTEAPRT
UNION ALL
SELECT 'BLOQUE 3 - valores', 'CNTEDCMS', NVL(CNTEDCMS, '(nulo)'), COUNT(*) FROM RHH.CNTE GROUP BY CNTEDCMS
UNION ALL
SELECT 'BLOQUE 3 - valores', 'CNTERTFN', NVL(CNTERTFN, '(nulo)'), COUNT(*) FROM RHH.CNTE GROUP BY CNTERTFN
ORDER BY 2, 3;
```

## Lo que hay que mandar de vuelta
La salida de los tres bloques. Si `alguna_nula` da más de 0, la corrección de esos contratos se decide aparte. Puede
ser un `UPDATE` con respaldo, pero antes hay que mirar contrato por contrato, porque un servicio profesional va en «N».
