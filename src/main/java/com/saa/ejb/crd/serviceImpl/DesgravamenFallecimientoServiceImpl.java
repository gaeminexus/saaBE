package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.ParticipeDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.service.DesgravamenFallecimientoService;
import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.ReglaCongelamientoFallecido;
import com.saa.ejb.crd.service.ReglaDesgravamenFallecimiento;
import com.saa.ejb.crd.service.ReglaFallecimiento;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.dto.DesgloseConceptosPrestamo;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.PreviaDesgravamen;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.Participe;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.EstadoParticipeEntidad;
import com.saa.rubros.EstadoPrestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class DesgravamenFallecimientoServiceImpl implements DesgravamenFallecimientoService {

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private ParticipeDaoService participeDaoService;

    @EJB
    private ProcesoPagoPrestamoService procesoPagoPrestamoService;

    @EJB
    private SaldoAporteService saldoAporteService;

    @Override
    public PreviaDesgravamen previaDesgravamen(Long idPrestamo, Double valorRecibido) throws Throwable {
        System.out.println("DesgravamenFallecimientoService.previaDesgravamen - préstamo: " + idPrestamo + " - recibido: " + valorRecibido);
        String apagada = ReglaFallecimiento.errorSiApagada();
        if (apagada != null) {
            throw new IncomeException(apagada);
        }
        if (idPrestamo == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: el préstamo es obligatorio");
        }
        Prestamo prestamo = prestamoDaoService.find(new Prestamo(), idPrestamo);
        if (prestamo == null) {
            throw new IncomeException("PRESTAMO_NO_ENCONTRADO: no existe el préstamo " + idPrestamo);
        }
        if (prestamo.getIdEstado() == null || !EstadoPrestamo.esVivo(prestamo.getIdEstado())) {
            throw new IncomeException("ESTADO_NO_PERMITE: el desgravamen se aplica a un préstamo vivo; el " + idPrestamo + " está en " + prestamo.getIdEstado() + ".");
        }
        Long idEntidad = prestamo.getEntidad() != null ? prestamo.getEntidad().getCodigo() : null;
        Entidad entidad = idEntidad != null ? entidadDaoService.find(new Entidad(), idEntidad) : null;
        if (entidad == null || entidad.getIdEstado() == null || entidad.getIdEstado() != EstadoParticipeEntidad.CESANTE_FALLECIDO) {
            throw new IncomeException("ESTADO_NO_PERMITE: el partícipe del préstamo " + idPrestamo + " no está registrado como fallecido (registre el fallecimiento primero).");
        }
        LocalDate fechaDeceso = fechaDeceso(idEntidad);
        if (fechaDeceso == null) {
            throw new IncomeException("FECHA_INVALIDA: el partícipe no tiene fecha de deceso en su ficha.");
        }

        PreviaDesgravamen p = new PreviaDesgravamen();
        p.idPrestamo = prestamo.getCodigo();
        p.idAsoprep = prestamo.getIdAsoprep();
        p.idEntidad = idEntidad;
        p.fechaDeceso = fechaDeceso;
        DesgloseConceptosPrestamo d = procesoPagoPrestamoService.calcularDesgloseConceptos(idPrestamo, fechaDeceso);
        p.capitalADeceso = redondear(d.getCapitalPendiente());
        p.interesADeceso = redondear(d.getInteresPendiente());
        p.valorADeceso = redondear(procesoPagoPrestamoService.simularPrecancelacion(idPrestamo, fechaDeceso).getValorTotalPrecancelacion());
        p.saldoCesantia = redondear(saldoAporteService.saldoPorEntidadYTipo(idEntidad, ReglaFallecimiento.TIPO_APORTE_CESANTIA));
        p.saldoJubilacion = redondear(saldoAporteService.saldoPorEntidadYTipo(idEntidad, ReglaFallecimiento.TIPO_APORTE_JUBILACION));

        double recibido = valorRecibido != null ? valorRecibido : 0.0;
        ReglaDesgravamenFallecimiento.Reparto r = ReglaDesgravamenFallecimiento.reparto(p.valorADeceso, recibido, p.saldoCesantia,
            p.saldoJubilacion, ReglaDesgravamenFallecimiento.limiteCondonacion());
        p.recibido = r.recibido;
        p.aplicadoDesgravamen = r.aplicadoDesgravamen;
        p.desdeCesantia = r.desdeCesantia;
        p.desdeJubilacion = r.desdeJubilacion;
        p.condonar = r.condonar;
        p.limiteCondonacion = r.limiteCondonacion;
        p.requiereDecisionEscrita = r.requiereDecisionEscrita;
        p.exceso = r.exceso;
        if (r.exceso > ReglaDesgravamenFallecimiento.TOLERANCIA) {
            p.destinosExceso.add(ReglaDesgravamenFallecimiento.DESTINO_OTRO_PRESTAMO);
            p.destinosExceso.add(ReglaDesgravamenFallecimiento.DESTINO_BENEFICIARIOS);
            p.destinosExceso.add(ReglaDesgravamenFallecimiento.DESTINO_OTROS_INGRESOS);
            p.advertencias.add("Lo recibido excede el saldo en " + r.exceso + ": elija el destino del exceso (nunca a depósitos por identificar).");
        }
        if (r.desdeCesantia + r.desdeJubilacion > 0.0) {
            p.advertencias.add("El faltante sale de la cuenta individual: primero cesantía y después jubilación; los rendimientos no se tocan.");
        }
        if (r.condonar > 0.0) {
            p.advertencias.add("Se condonarían " + r.condonar + (r.requiereDecisionEscrita
                ? ", por encima del límite de " + r.limiteCondonacion + ": exige la decisión escrita del responsable (documento, usuario responsable y motivo)."
                : " (dentro del límite de " + r.limiteCondonacion + ")."));
        }
        if (!ReglaCongelamientoFallecido.activa()) {
            p.advertencias.add("El congelamiento no está encendido (saa.crd.fallecimiento.congelarPrestamos): el préstamo puede haber devengado mora e interés"
                + " después del deceso; la precancelación a la fecha del deceso no la incluye.");
        }
        return p;
    }

    private LocalDate fechaDeceso(Long idEntidad) throws Throwable {
        Participe ultimo = null;
        List<Participe> fichas = participeDaoService.selectByEntidad(idEntidad);
        if (fichas != null) {
            for (Participe f : fichas) {
                if (ultimo == null || (f.getCodigo() != null && ultimo.getCodigo() != null && f.getCodigo() > ultimo.getCodigo())) {
                    ultimo = f;
                }
            }
        }
        return ultimo != null && ultimo.getFechaFallecimiento() != null ? ultimo.getFechaFallecimiento().toLocalDate() : null;
    }

    private static double redondear(Double v) {
        return v == null ? 0.0 : Math.round(v * 100.0) / 100.0;
    }
}
