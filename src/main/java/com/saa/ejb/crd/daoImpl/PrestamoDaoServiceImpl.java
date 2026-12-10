package com.saa.ejb.crd.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.model.crd.Prestamo;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class PrestamoDaoServiceImpl extends EntityDaoImpl<Prestamo> implements PrestamoDaoService {

    // Inicializa persistence context
    @PersistenceContext
    EntityManager em;

    @Override
    public Long selectMaxIdAsoprep() throws Throwable {
        System.out.println("PrestamoDaoService.selectMaxIdAsoprep");
        // Sin try/catch a propósito: un error no puede convertirse en "no hay ninguno".
        Object maximo = em.createQuery("SELECT MAX(p.idAsoprep) FROM Prestamo p").getSingleResult();
        return maximo != null ? ((Number) maximo).longValue() : null;
    }

    @Override
    public Prestamo selectByIdAsoprep(Long idAsoprep) throws Throwable {
        if (idAsoprep == null) {
            return null;
        }
        
        try {
            Query query = em.createQuery("SELECT p FROM Prestamo p WHERE p.idAsoprep = :idAsoprep");
            query.setParameter("idAsoprep", idAsoprep);
            
            @SuppressWarnings("unchecked")
            List<Prestamo> resultados = query.getResultList();
            
            if (resultados != null && !resultados.isEmpty()) {
                return resultados.get(0);
            }
            
            return null;
            
        } catch (NoResultException e) {
            return null;
        } catch (Exception e) {
            System.err.println("Error al buscar préstamo por idAsoprep: " + e.getMessage());
            e.printStackTrace();
            throw e;
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Prestamo> selectByEntidadYProductoActivos(String rolPetroComercial, String codigoPetroProducto) throws Throwable {
        try {
            // Convertir el rolPetroComercial a Long ya que el campo en la entidad es Long
            Long rolPetroLong = null;
            if (rolPetroComercial != null && !rolPetroComercial.trim().isEmpty()) {
                try {
                    rolPetroLong = Long.parseLong(rolPetroComercial);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("El ROL Petro debe ser un número válido: " + rolPetroComercial, e);
                }
            }
            
            String jpql = "SELECT p FROM Prestamo p " +
                         "WHERE p.entidad.rolPetroComercial = :rolPetro " +
                         "AND p.producto.codigoPetro = :codigoProducto " +
                         "AND p.idEstado IN (2, 8, 10, 11)";
            
            Query query = em.createQuery(jpql);
            query.setParameter("rolPetro", rolPetroLong);
            query.setParameter("codigoProducto", codigoPetroProducto);
            
            return query.getResultList();
            
        } catch (Exception e) {
            System.err.println("Error al buscar préstamos activos: " + e.getMessage());
            e.printStackTrace();
            throw e;
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Prestamo> selectByEntidadYProductoActivosById(Long codigoEntidad, Long codigoProducto) throws Throwable {
        try {
            String jpql = "SELECT p FROM Prestamo p " +
                         "WHERE p.entidad.codigo = :codigoEntidad " +
                         "AND p.producto.codigo = :codigoProducto " +
                         "AND p.idEstado IN (2, 8, 10, 11)";
            
            Query query = em.createQuery(jpql);
            query.setParameter("codigoEntidad", codigoEntidad);
            query.setParameter("codigoProducto", codigoProducto);
            
            return query.getResultList();
            
        } catch (Exception e) {
            System.err.println("Error al buscar préstamos activos por IDs: " + e.getMessage());
            e.printStackTrace();
            // NO lanzar excepción - retornar lista vacía para no detener el proceso
            // El error se registrará como novedad en el nivel superior
            return new java.util.ArrayList<>();
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Prestamo> selectByEntidadYProductoVigentesAlCorte(Long codigoEntidad, Long codigoProducto,
            java.time.LocalDateTime fechaCorte) throws Throwable {
        System.out.println("PrestamoDaoServiceImpl.selectByEntidadYProductoVigentesAlCorte - entidad " + codigoEntidad
            + ", producto " + codigoProducto + ", corte " + fechaCorte);
        try {
            // DS-15: los terminales que pueden estar «vigentes al corte» son 3, 4 y 9. El 5 (novado) y el 13
            // (reestructurado) NO: su cuota 7 con fecha de pago nula pasaba por «no saldada al corte» y la reapertura los
            // revivía con el asiento de sustitución vivo. Si no aparecen aquí, estabaVigenteAlCorte da false y el dinero
            // sigue la ruta de rechazo de cada proceso (CBCR: el cobro queda APROBADO sin aplicar; pensión: excedente al
            // aporte 23; Petro: fila sin pago del resumen). El destino definitivo lo decide el cuadre.
            String jpql = "SELECT p FROM Prestamo p " +
                         "WHERE p.entidad.codigo = :codigoEntidad " +
                         "AND p.producto.codigo = :codigoProducto " +
                         "AND (p.idEstado IN (2, 8, 10, 11) " +
                         "  OR (p.idEstado IN (3, 4, 9) " +
                         "      AND (p.fechaInicio IS NULL OR p.fechaInicio <= :fechaCorte) " +
                         "      AND EXISTS (SELECT 1 FROM DetallePrestamo d0 WHERE d0.prestamo.codigo = p.codigo " +
                         "          AND d0.fechaVencimiento <= :fechaCorte) " +
                         "      AND EXISTS (SELECT 1 FROM DetallePrestamo d WHERE d.prestamo.codigo = p.codigo " +
                         "          AND (d.estado IS NULL OR d.estado NOT IN (4, 7) " +
                         "               OR d.fechaPagado IS NULL OR d.fechaPagado > :fechaCorte)))) " +
                         "ORDER BY p.codigo";
            Query query = em.createQuery(jpql);
            query.setParameter("codigoEntidad", codigoEntidad);
            query.setParameter("codigoProducto", codigoProducto);
            query.setParameter("fechaCorte", fechaCorte);
            return query.getResultList();
        } catch (Exception e) {
            System.err.println("Error en selectByEntidadYProductoVigentesAlCorte: " + e.getMessage());
            e.printStackTrace();
            return new java.util.ArrayList<>();
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Prestamo> selectByRangoFechas(java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable {
        Query query = em.createQuery(
            "select p from Prestamo p " +
            "where p.fecha >= :fechaInicio and p.fecha <= :fechaFin"
        );
        query.setParameter("fechaInicio", fechaInicio);
        query.setParameter("fechaFin", fechaFin);
        return query.getResultList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Prestamo> selectByEstado(Long estado) throws Throwable {
        Query query = em.createQuery(
            "select p from Prestamo p where p.idEstado = :estado"
        );
        query.setParameter("estado", estado);
        return query.getResultList();
    }

    @Override
    public List<Prestamo> selectByEstados(List<Long> estados) throws Throwable {
        if (estados == null || estados.isEmpty()) {
            return new java.util.ArrayList<>();
        }
        Query query = em.createQuery("select p from Prestamo p where p.idEstado in :estados");
        query.setParameter("estados", estados);
        return query.getResultList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Object[]> selectCandidatosDesgravamen(java.time.LocalDate fechaCorte, boolean incluirPlazoVencido) throws Throwable {
        System.out.println("PrestamoDaoServiceImpl.selectCandidatosDesgravamen - corte: " + fechaCorte + " - incluirPlazoVencido: " + incluirPlazoVencido);
        // Un pago anulado no cuenta (PGPRANUL nulo = histórico anterior al ALTER). Cuota 4/7 no cuenta; DTPRESTD nulo sí.
        // Plazo vigente: alguna cuota no 4/7 con vencimiento > corte (>= corte + 1 día, mismo criterio «>» de S15).
        // S19: la base es el SALDO INSOLUTO a la fecha de corte = DTPRSICP de la primera cuota (sin contar las CANCELADA ANTICIPADA 7) con
        // vencimiento >= primer día del mes de corte, en orden de vencimiento; si esa cuota no tiene DTPRSICP > 0, la siguiente que sí lo tenga.
        // Si ninguna lo tiene, la base cae al capital impago de todas las cuotas no 4/7 (el cálculo anterior) y SIN_INSOLUTO = 1.
        String sql = "SELECT p.PRSTCDGO, p.PRSTIDAS, p.PRSTIDST, e.ENTDRZNS, e.ENTDNMID, t.TPPRNMBR, "
            + "       NVL((SELECT MIN(i.DTPRSICP) KEEP (DENSE_RANK FIRST ORDER BY i.DTPRFCVN, i.DTPRCDGO) FROM CRD.DTPR i "
            + "            WHERE i.PRSTCDGO = p.PRSTCDGO AND (i.DTPRESTD IS NULL OR i.DTPRESTD <> 7) "
            + "              AND i.DTPRFCVN >= :inicioMes AND i.DTPRSICP > 0), "
            + "           SUM(GREATEST(0, ROUND(NVL(d.DTPRCPTL, 0) - NVL(pg.CAPITAL_PAGADO, 0), 2)))) AS SALDO, "
            + "       CASE WHEN (SELECT COUNT(*) FROM CRD.DTPR i2 WHERE i2.PRSTCDGO = p.PRSTCDGO AND (i2.DTPRESTD IS NULL OR i2.DTPRESTD <> 7) "
            + "                   AND i2.DTPRFCVN >= :inicioMes AND i2.DTPRSICP > 0) = 0 THEN 1 ELSE 0 END AS SIN_INSOLUTO "
            + "FROM CRD.PRST p "
            + "JOIN CRD.DTPR d ON d.PRSTCDGO = p.PRSTCDGO "
            + "LEFT JOIN (SELECT DTPRCDGO, SUM(NVL(PGPRCPPG, 0)) AS CAPITAL_PAGADO FROM CRD.PGPR "
            + "           WHERE PGPRANUL IS NULL OR PGPRANUL = 0 GROUP BY DTPRCDGO) pg ON pg.DTPRCDGO = d.DTPRCDGO "
            + "LEFT JOIN CRD.ENTD e ON e.ENTDCDGO = p.ENTDCDGO "
            + "LEFT JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO "
            + "LEFT JOIN CRD.TPPR t ON t.TPPRCDGO = pr.TPPRCDGO "
            + "WHERE p.PRSTIDST IN (" + (incluirPlazoVencido ? "2, 11, 8" : "2, 11") + ") "
            // Concedido hasta el día de corte inclusive (S17). PRSTFCHA trae horas por el desfase de zona: < corte + 1 día a las 00:00.
            + "  AND COALESCE(p.PRSTFCHA, p.PRSTFCIN) < :hastaConcesion "
            + "  AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4, 7)) "
            + "GROUP BY p.PRSTCDGO, p.PRSTIDAS, p.PRSTIDST, e.ENTDRZNS, e.ENTDNMID, t.TPPRNMBR "
            // S26: un DE PLAZO VENCIDO (8) entra aunque no tenga cuota posterior (el WHERE ya garantiza una cuota no 4/7).
            + "HAVING (SUM(CASE WHEN d.DTPRFCVN >= :desde THEN 1 ELSE 0 END) > 0 OR p.PRSTIDST = 8) "
            + "ORDER BY p.PRSTCDGO";
        Query query = em.createNativeQuery(sql);
        query.setParameter("desde", fechaCorte.plusDays(1).atStartOfDay());
        query.setParameter("hastaConcesion", fechaCorte.plusDays(1).atStartOfDay());
        query.setParameter("inicioMes", fechaCorte.withDayOfMonth(1).atStartOfDay());
        return query.getResultList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Prestamo> selectSustitutosEnCurso(Long idOriginal, Long idExcluido) throws Throwable {
        if (idOriginal == null) {
            return new java.util.ArrayList<>();
        }
        // Dos consultas en vez de «:excluido IS NULL OR …»: un parámetro nulo sin tipo falla en Oracle.
        Query query = em.createQuery("SELECT p FROM Prestamo p WHERE p.idPrestamoOriginal = :original "
            + "AND p.idEstado IN (1, 6, 14)" + (idExcluido != null ? " AND p.codigo <> :excluido" : "")
            + " ORDER BY p.codigo");
        query.setParameter("original", idOriginal);
        if (idExcluido != null) {
            query.setParameter("excluido", idExcluido);
        }
        return query.getResultList();
    }

    @Override
    public Object[] selectResumenSolicitudes(java.time.LocalDateTime desde, java.time.LocalDateTime hastaExclusivo,
            Long idFilial, Long idProducto) throws Throwable {
        System.out.println("PrestamoDaoServiceImpl.selectResumenSolicitudes - " + desde + " a " + hastaExclusivo
            + " - filial " + idFilial + " - producto " + idProducto);
        // reg = fecha de registro (PRSTFCRG; respaldo PRSTFCHA / PRSTFCIN). dsm = fecha del desembolso (PRSTFCAC, respaldo reg).
        // Desembolsada = el dinero salió: todos los estados menos 1, 6, 7, 12 y 14.
        String sql = "SELECT "
            + " NVL(SUM(CASE WHEN reg >= :desde AND reg < :hasta THEN 1 ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN reg >= :desde AND reg < :hasta THEN mnt ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN est IN (1, 6) AND reg >= :desde AND reg < :hasta THEN 1 ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN est IN (1, 6) AND reg >= :desde AND reg < :hasta THEN mnt ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN est = 14 AND reg >= :desde AND reg < :hasta THEN 1 ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN est = 14 AND reg >= :desde AND reg < :hasta THEN mnt ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN est IN (2, 3, 4, 5, 8, 9, 10, 11, 13) AND dsm >= :desde AND dsm < :hasta THEN 1 ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN est IN (2, 3, 4, 5, 8, 9, 10, 11, 13) AND dsm >= :desde AND dsm < :hasta THEN mnt ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN est = 7 AND reg >= :desde AND reg < :hasta THEN 1 ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN est = 7 AND reg >= :desde AND reg < :hasta THEN mnt ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN est = 12 AND reg >= :desde AND reg < :hasta THEN 1 ELSE 0 END), 0), "
            + " NVL(SUM(CASE WHEN est = 12 AND reg >= :desde AND reg < :hasta THEN mnt ELSE 0 END), 0) "
            + "FROM (SELECT NVL(p.PRSTIDST, 0) AS est, NVL(p.PRSTMNSL, 0) AS mnt, "
            + "             COALESCE(p.PRSTFCRG, p.PRSTFCHA, p.PRSTFCIN) AS reg, "
            + "             COALESCE(p.PRSTFCAC, p.PRSTFCRG, p.PRSTFCHA, p.PRSTFCIN) AS dsm "
            + "      FROM CRD.PRST p "
            + (idFilial != null ? "      JOIN CRD.ENTD e ON e.ENTDCDGO = p.ENTDCDGO AND e.FLLLCDGO = :filial " : "")
            + "      WHERE 1 = 1 " + (idProducto != null ? "AND p.PRDCCDGO = :producto " : "") + ")";
        Query query = em.createNativeQuery(sql);
        query.setParameter("desde", desde);
        query.setParameter("hasta", hastaExclusivo);
        if (idFilial != null) {
            query.setParameter("filial", idFilial);
        }
        if (idProducto != null) {
            query.setParameter("producto", idProducto);
        }
        return (Object[]) query.getSingleResult();
    }

    @Override
    public Prestamo referencia(Long codigo) {
        return em.getReference(Prestamo.class, codigo);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Prestamo> selectVigentesByEntidad(Long codigoEntidad) throws Throwable {
        System.out.println("PrestamoDaoServiceImpl.selectVigentesByEntidad - Entidad: "
            + codigoEntidad);

        if (codigoEntidad == null) {
            return new java.util.ArrayList<>();
        }

        try {
            // idEstado (PRSTIDST) es el estado operativo. NUNCA estadoPrestamo (ESPSCDGO),
            // que es la FK al catálogo CRD.ESPS.
            // Solo los préstamos VIVOS (lista blanca 2, 8, 10, 11): el dinero ya se entregó. Un GENERADO, APROBADO,
            // pendiente, rechazado o anulado no es deuda (BARRIDO-ESTADO-GENERADO-COMO-VIGENTE.md).
            String jpql = "SELECT p FROM Prestamo p " +
                         "WHERE p.entidad.codigo = :codigoEntidad " +
                         "AND p.idEstado IN (2, 8, 10, 11) " +
                         "ORDER BY p.codigo ASC";

            Query query = em.createQuery(jpql);
            query.setParameter("codigoEntidad", codigoEntidad);

            List<Prestamo> resultados = query.getResultList();
            System.out.println("  Préstamos vigentes encontrados: "
                + (resultados != null ? resultados.size() : 0));
            return resultados;

        } catch (Exception e) {
            System.err.println("Error en selectVigentesByEntidad: " + e.getMessage());
            e.printStackTrace();
            // NO lanzar excepción - retornar lista vacía para no detener el proceso.
            // Este método alimenta un aviso informativo: un fallo de consulta no debe
            // romper la pantalla de devolución.
            return new java.util.ArrayList<>();
        }
    }

    @SuppressWarnings("unchecked")
	@Override
    public List<Prestamo> selectByEntidad(Long codigoEntidad) throws Throwable {
        System.out.println("PrestamoDaoServiceImpl.selectByEntidad - Entidad: " + codigoEntidad);

        if (codigoEntidad == null) {
            return new java.util.ArrayList<>();
        }

        Query query = em.createQuery(
            "SELECT p FROM Prestamo p WHERE p.entidad.codigo = :codigoEntidad ORDER BY p.codigo");
        query.setParameter("codigoEntidad", codigoEntidad);

        List<Prestamo> resultados = query.getResultList();
        System.out.println("  Préstamos encontrados: " + (resultados != null ? resultados.size() : 0));
        return resultados;
    }

    @Override
    public long countVigentesMoraVencidosByEntidad(Long codigoEntidad) throws Throwable {
        Query query = em.createQuery(
            "select count(p) from Prestamo p " +
            "where p.entidad.codigo = :codigoEntidad " +
            "  and p.idEstado in (2, 8, 11)"
        );
        query.setParameter("codigoEntidad", codigoEntidad);
        return ((Number) query.getSingleResult()).longValue();
    }

    @Override
    public long countPrestamosConUltimaCuotaEnPeriodoByEntidad(Long codigoEntidad,
            java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable {
        // Cuenta préstamos cancelados (3) o cancelados anticipados (4) de la entidad
        // cuya última cuota (MAX numeroCuota) tenga fechaVencimiento >= fechaInicio del período
        Query query = em.createQuery(
            "select count(p) from Prestamo p " +
            "where p.entidad.codigo = :codigoEntidad " +
            "  and p.idEstado in (3, 4) " +
            "  and exists (" +
            "    select 1 from DetallePrestamo d " +
            "    where d.prestamo.codigo = p.codigo " +
            "      and d.numeroCuota = (" +
            "          select max(d2.numeroCuota) from DetallePrestamo d2 " +
            "          where d2.prestamo.codigo = p.codigo" +
            "      )" +
            "      and d.fechaVencimiento >= :fechaInicio " +
            "  )"
        );
        query.setParameter("codigoEntidad", codigoEntidad);
        query.setParameter("fechaInicio", fechaInicio);
        return ((Number) query.getSingleResult()).longValue();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Object[]> selectCodigosYEstadoExistentes(List<Long> codigos) throws Throwable {
        System.out.println("PrestamoDaoServiceImpl.selectCodigosYEstadoExistentes - códigos solicitados: "
            + (codigos != null ? codigos.size() : 0));

        if (codigos == null || codigos.isEmpty()) {
            return new java.util.ArrayList<>();
        }

        // Fragmentado en bloques de 900: Oracle limita IN (...) a 1000 elementos (ORA-01795).
        final int TAMANIO_BLOQUE = 900;
        List<Object[]> existentes = new java.util.ArrayList<>();
        for (int inicio = 0; inicio < codigos.size(); inicio += TAMANIO_BLOQUE) {
            List<Long> bloque = codigos.subList(inicio, Math.min(inicio + TAMANIO_BLOQUE, codigos.size()));

            Query query = em.createQuery("SELECT p.codigo, p.idEstado FROM Prestamo p WHERE p.codigo IN :codigos");
            query.setParameter("codigos", bloque);
            existentes.addAll(query.getResultList());
        }

        System.out.println("  Códigos existentes: " + existentes.size());
        return existentes;
    }


    @Override
    @SuppressWarnings("unchecked")
    public List<Prestamo> selectByEntidadEstadoConOrdenPago(Long idEntidad, Long idEstado) throws Throwable {
        Query query = em.createQuery(
            "select p from Prestamo p where p.entidad.codigo = :idEntidad and p.idEstado = :estado "
            + "and p.idPagoProgramado is not null");
        query.setParameter("idEntidad", idEntidad);
        query.setParameter("estado", idEstado);
        return query.getResultList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Prestamo> selectConEntidadYProducto(List<Long> idsPrestamo) throws Throwable {
        List<Prestamo> resultado = new java.util.ArrayList<>();
        if (idsPrestamo == null) {
            return resultado;
        }
        for (int desde = 0; desde < idsPrestamo.size(); desde += 900) {
            Query query = em.createQuery("select p from Prestamo p left join fetch p.entidad left join fetch p.producto where p.codigo in :ids");
            query.setParameter("ids", idsPrestamo.subList(desde, Math.min(desde + 900, idsPrestamo.size())));
            resultado.addAll(query.getResultList());
        }
        return resultado;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Object[]> selectVencimientoCuotaBase(List<Long> idsPrestamo, java.time.LocalDate fechaCorte) throws Throwable {
        List<Object[]> resultado = new java.util.ArrayList<>();
        if (idsPrestamo == null) {
            return resultado;
        }
        for (int desde = 0; desde < idsPrestamo.size(); desde += 900) {
            Query query = em.createNativeQuery("SELECT i.PRSTCDGO, MIN(i.DTPRFCVN) KEEP (DENSE_RANK FIRST ORDER BY i.DTPRFCVN, i.DTPRCDGO) "
                + "FROM CRD.DTPR i WHERE i.PRSTCDGO IN (:ids) AND (i.DTPRESTD IS NULL OR i.DTPRESTD <> 7) "
                + "AND i.DTPRFCVN >= :inicioMes AND i.DTPRSICP > 0 GROUP BY i.PRSTCDGO");
            query.setParameter("ids", idsPrestamo.subList(desde, Math.min(desde + 900, idsPrestamo.size())));
            query.setParameter("inicioMes", fechaCorte.withDayOfMonth(1).atStartOfDay());
            resultado.addAll(query.getResultList());
        }
        return resultado;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Object[]> selectTerminalesAsegurablesAlCorte(java.time.LocalDate fechaCorte) throws Throwable {
        System.out.println("PrestamoDaoServiceImpl.selectTerminalesAsegurablesAlCorte - corte: " + fechaCorte);
        Query query = em.createNativeQuery("SELECT x.PRSTCDGO, x.SALDO FROM ("
            + "SELECT p.PRSTCDGO, (SELECT MIN(i.DTPRSICP) KEEP (DENSE_RANK FIRST ORDER BY i.DTPRFCVN, i.DTPRCDGO) FROM CRD.DTPR i "
            + "  WHERE i.PRSTCDGO = p.PRSTCDGO AND (i.DTPRESTD IS NULL OR i.DTPRESTD <> 7) "
            + "    AND i.DTPRFCVN >= :inicioMes AND i.DTPRSICP > 0) AS SALDO "
            + "FROM CRD.PRST p WHERE p.PRSTIDST IN (3, 4, 5, 13) AND COALESCE(p.PRSTFCHA, p.PRSTFCIN) < :hastaConcesion) x "
            + "WHERE x.SALDO IS NOT NULL ORDER BY x.PRSTCDGO");
        query.setParameter("inicioMes", fechaCorte.withDayOfMonth(1).atStartOfDay());
        query.setParameter("hastaConcesion", fechaCorte.plusDays(1).atStartOfDay());
        return query.getResultList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Object[]> selectUltimaCuotaVigente(List<Long> idsPrestamo) throws Throwable {
        System.out.println("PrestamoDaoServiceImpl.selectUltimaCuotaVigente - préstamos: " + (idsPrestamo != null ? idsPrestamo.size() : 0));
        List<Object[]> resultado = new java.util.ArrayList<>();
        if (idsPrestamo == null) {
            return resultado;
        }
        for (int desde = 0; desde < idsPrestamo.size(); desde += 900) {
            Query query = em.createNativeQuery("SELECT i.PRSTCDGO, MAX(i.DTPRFCVN) FROM CRD.DTPR i WHERE i.PRSTCDGO IN (:ids) "
                + "AND (i.DTPRESTD IS NULL OR i.DTPRESTD <> 7) GROUP BY i.PRSTCDGO");
            query.setParameter("ids", idsPrestamo.subList(desde, Math.min(desde + 900, idsPrestamo.size())));
            resultado.addAll(query.getResultList());
        }
        return resultado;
    }
}
