-- 450 - BARRIDO (SOLO LECTURA): cuotas con capital o interes pagado de mas, y los PGPR implicados.
--
-- Regla: la de SOBREIMPUTADA de PrelacionCuotas.detectarRotura: cuota con vencimiento desde el 1-jun-2025 (si en el
-- servidor esta definida saa.cartera.prelacionDesde, cambiar la fecha en la CTE base) cuyos pagos vigentes pagan mas
-- capital o mas interes que la cuota, con algun pago NO exento y ninguno exento. Exento: PRECANCELACION, ABONO_CAPITAL,
-- ACUERDO_CONDONACION o PGPRSLOT > 0,01. Una fila por cuota y PGPR vigente de esa cuota.
--
-- PATRON_RETROACTIVO = 'SI': ese PGPR se registro despues (PGPRFCRG) que otro pago vigente no exento del mismo prestamo
-- con fecha de pago (dia) posterior.
--
-- NO es identico a GET /rest/prelacioncuotas/control?corte=hoy (filas SOBREIMPUTADA):
--   * el control deja fuera los prestamos fuera de cartera (estados 0,1,6,7,12,14) y cancelados (3,4,5,9,13); aqui salen
--     todos, y la columna EN_CONTROL dice 'NO' en esos;
--   * el control solo cuenta pagos con fecha hasta hoy (o sin fecha) y prestamos con PRSTFCHA hasta hoy; aqui, todo pago vigente;
--   * el control da una fila por prestamo con la suma del exceso; aqui, el detalle por cuota y pago.
-- Ninguno de los dos mira el exceso en seguro, desgravamen, mora o interes vencido: solo capital e interes.
--
-- No modifica nada. El resultado trae codigos y montos: tratarlo como informacion reservada.

WITH base AS (
  SELECT TO_DATE('2025-06-01', 'YYYY-MM-DD') AS desde FROM DUAL
),
pg AS (
  SELECT g.PGPRCDGO, g.DTPRCDGO, d.PRSTCDGO, g.PGPRTPOO, g.PGPRFCHA, g.PGPRFCRG, g.PGPRUSRG, g.EVPRCDGO, g.CRARCDGO,
         NVL(g.PGPRCPPG,0) AS capital, NVL(g.PGPRINPG,0) AS interes, NVL(g.PGPRVLRR,0) AS valor,
         CASE WHEN NVL(g.PGPRTPOO,'-') IN ('PRECANCELACION', 'ABONO_CAPITAL', 'ACUERDO_CONDONACION')
                OR NVL(g.PGPRSLOT,0) > 0.01 THEN 1 ELSE 0 END AS exento
  FROM CRD.PGPR g
  JOIN CRD.DTPR d ON d.DTPRCDGO = g.DTPRCDGO
  WHERE NVL(g.PGPRANUL,0) = 0
),
cuota AS (
  SELECT d.DTPRCDGO, d.PRSTCDGO, d.DTPRNMCT, d.DTPRFCVN, d.DTPRESTD,
         NVL(d.DTPRCPTL,0) AS capital_cuota, NVL(d.DTPRINTR,0) AS interes_cuota,
         SUM(pg.capital) AS capital_pagado, SUM(pg.interes) AS interes_pagado,
         GREATEST(ROUND(SUM(pg.capital) - NVL(d.DTPRCPTL,0), 2), 0) AS exceso_capital,
         GREATEST(ROUND(SUM(pg.interes) - NVL(d.DTPRINTR,0), 2), 0) AS exceso_interes,
         SUM(CASE WHEN pg.exento = 0 THEN pg.capital + pg.interes ELSE 0 END) AS no_exento,
         SUM(pg.exento) AS exentos
  FROM CRD.DTPR d
  JOIN pg ON pg.DTPRCDGO = d.DTPRCDGO
  CROSS JOIN base
  WHERE d.DTPRFCVN >= base.desde
  GROUP BY d.DTPRCDGO, d.PRSTCDGO, d.DTPRNMCT, d.DTPRFCVN, d.DTPRESTD, d.DTPRCPTL, d.DTPRINTR
),
sobre AS (
  SELECT * FROM cuota
  WHERE exceso_capital + exceso_interes > 0.01 AND no_exento > 0.01 AND exentos = 0
),
retro AS (
  SELECT x.PGPRCDGO, MAX(TRUNC(CAST(y.PGPRFCHA AS DATE))) AS fecha_pago_anterior_en_registro
  FROM pg x
  JOIN pg y ON y.PRSTCDGO = x.PRSTCDGO AND y.exento = 0 AND y.PGPRFCRG < x.PGPRFCRG
           AND TRUNC(CAST(y.PGPRFCHA AS DATE)) > TRUNC(CAST(x.PGPRFCHA AS DATE))
  WHERE x.exento = 0 AND x.PRSTCDGO IN (SELECT PRSTCDGO FROM sobre)
  GROUP BY x.PGPRCDGO
)
SELECT s.PRSTCDGO, p.PRSTIDAS, p.PRSTIDST,
       CASE WHEN NVL(p.PRSTIDST,0) IN (0,1,6,7,12,14,3,4,5,9,13) THEN 'NO' ELSE 'SI' END AS EN_CONTROL,
       s.DTPRNMCT AS CUOTA, s.DTPRFCVN AS VENCIMIENTO, s.DTPRESTD AS ESTADO_CUOTA,
       s.capital_cuota, s.capital_pagado, s.exceso_capital,
       s.interes_cuota, s.interes_pagado, s.exceso_interes,
       pg.PGPRCDGO, pg.PGPRTPOO AS TIPO, pg.PGPRFCHA AS FECHA_PAGO, pg.PGPRFCRG AS FECHA_REGISTRO,
       pg.PGPRUSRG AS USUARIO, pg.EVPRCDGO AS EVENTO, pg.CRARCDGO AS CARGA,
       pg.valor AS VALOR_PGPR, pg.capital AS CAPITAL_PGPR, pg.interes AS INTERES_PGPR,
       CASE WHEN retro.PGPRCDGO IS NOT NULL THEN 'SI' ELSE 'NO' END AS PATRON_RETROACTIVO,
       retro.fecha_pago_anterior_en_registro AS FECHA_POSTERIOR_YA_REGISTRADA
FROM sobre s
JOIN CRD.PRST p ON p.PRSTCDGO = s.PRSTCDGO
JOIN pg ON pg.DTPRCDGO = s.DTPRCDGO
LEFT JOIN retro ON retro.PGPRCDGO = pg.PGPRCDGO
ORDER BY s.PRSTCDGO, s.DTPRNMCT, pg.PGPRFCRG, pg.PGPRCDGO;
