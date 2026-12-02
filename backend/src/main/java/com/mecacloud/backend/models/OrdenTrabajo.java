package com.mecacloud.backend.models;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "ordenes_trabajo")
public class OrdenTrabajo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_orden")
    private Integer idOrden;

    @ManyToOne
    @JoinColumn(name = "placa", nullable = false)
    private Vehiculo vehiculo;

    @ManyToOne
    @JoinColumn(name = "id_mecanico")
    private Usuario mecanico;

    @Column(name = "estado", nullable = false, length = 20)
    private String estado = "PENDIENTE";

    @Column(name = "descripcion_falla", nullable = false, columnDefinition = "TEXT")
    private String descripcionFalla;

    @Column(name = "fecha_ingreso", updatable = false)
    private LocalDateTime fechaIngreso;

    @Column(name = "fecha_entrega")
    private LocalDateTime fechaEntrega;

    // --- CAMPOS DE FACTURACIÓN ELECTRÓNICA DIAN ---
    @Column(name = "numero_factura_dian", length = 30)
    private String numeroFacturaDian;

    @Column(name = "cufe", length = 255)
    private String cufe;

    @Column(name = "url_pdf_dian", columnDefinition = "TEXT")
    private String urlPdfDian;

    @Column(name = "estado_dian", length = 20)
    private String estadoDian = "SIN_EMITIR";

    // Se ejecuta automáticamente justo antes de guardar en PostgreSQL
    @PrePersist
    protected void alCrear() {
        this.fechaIngreso = LocalDateTime.now();
        if (this.estado == null || this.estado.isBlank()) {
            this.estado = "PENDIENTE";
        }
    }
}