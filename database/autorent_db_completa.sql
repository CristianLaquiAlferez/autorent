-- ============================================================
-- AUTORENT - BASE DE DATOS COMPLETA (estructura + datos de demostración)
-- Versión final del 19/11/2026. Para XAMPP (MySQL/MariaDB) con phpMyAdmin o HeidiSQL.
--
-- Cómo usarla: en phpMyAdmin abra la pestaña "Importar" y elija este archivo
-- (o en HeidiSQL: Archivo > Cargar archivo SQL > Ejecutar). Crea la base autorent_db,
-- sus 8 tablas y los datos de demostración.
--
-- ATENCIÓN: reemplaza los datos que ya tenga la base autorent_db (borra y vuelve a cargar
-- usuarios, autos, reservas, pagos, devoluciones, mantenimientos, comprobantes e historial).
--
-- Cuentas incluidas (contraseñas cifradas con BCrypt):
--   admin / Admin123*            trabajador / Trabajador123*         cliente / Cliente123*
--   demo.ana y demo.jorge: clientes de ejemplo con reservas en distintos estados (sin acceso).
-- Las fechas de las reservas de ejemplo son relativas al 19/11/2026.
-- ============================================================

-- AUTORENT - BASE DE DATOS PARA HEIDISQL + XAMPP (MySQL / MariaDB) - UNIDAD 2
-- Importar una sola vez. No elimina tablas ni registros existentes.
-- Unidad 2: agrega pagos en línea (columna pagos.detalle), comprobantes electrónicos (tabla comprobantes)
-- y trazabilidad: quién confirmó o rechazó cada pago y por qué (pagos.procesado_por, pagos.observacion),
-- evidencia de cada devolución (devoluciones.codigo_operacion) y la bitácora de cada reserva (tabla historial_reservas).
-- Si ya tenía la base de la unidad 1, NO hace falta importar nada: Spring Boot (ddl-auto=update)
-- agrega las columnas y tablas nuevas al arrancar. Este script sirve para una instalación nueva.
-- Las tablas de negocio empiezan vacias; Spring Boot registra usuarios y autos
-- de demostracion solo si todavia no existen. Los datos nuevos se guardan solos.
-- Compatible con XAMPP / MariaDB 10.4+ y MySQL 8.0+.

CREATE DATABASE IF NOT EXISTS autorent_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE autorent_db;

CREATE TABLE IF NOT EXISTS usuarios (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(60) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    nombres VARCHAR(80) NOT NULL,
    apellidos VARCHAR(80) NOT NULL,
    documento VARCHAR(20) NOT NULL,
    correo VARCHAR(120) NOT NULL,
    telefono VARCHAR(20) NULL,
    direccion VARCHAR(200) NULL,
    rol VARCHAR(20) NOT NULL,
    activo TINYINT(1) NOT NULL DEFAULT 1,
    creado_en DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_usuario_username UNIQUE (username),
    CONSTRAINT uk_usuario_documento UNIQUE (documento),
    CONSTRAINT uk_usuario_correo UNIQUE (correo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS autos (
    id BIGINT NOT NULL AUTO_INCREMENT,
    placa VARCHAR(15) NOT NULL,
    marca VARCHAR(60) NOT NULL,
    modelo VARCHAR(60) NOT NULL,
    anio INT NOT NULL,
    categoria VARCHAR(40) NOT NULL,
    color VARCHAR(40) NULL,
    tarifa_diaria DECIMAL(10,2) NOT NULL,
    descripcion VARCHAR(500) NULL,
    estado VARCHAR(20) NOT NULL,
    imagen_url VARCHAR(1000) NULL,
    creado_en DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_auto_placa UNIQUE (placa)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS reservas (
    id BIGINT NOT NULL AUTO_INCREMENT,
    auto_id BIGINT NOT NULL,
    cliente_id BIGINT NOT NULL,
    fecha_inicio DATE NOT NULL,
    fecha_fin DATE NOT NULL,
    dias INT NOT NULL,
    tarifa_diaria DECIMAL(10,2) NOT NULL,
    total DECIMAL(12,2) NOT NULL,
    estado VARCHAR(30) NOT NULL,
    telefono_devolucion VARCHAR(20) NULL,
    observacion VARCHAR(500) NULL,
    creado_en DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_reserva_auto_fechas (auto_id, fecha_inicio, fecha_fin),
    KEY idx_reserva_auto_estado (auto_id, estado),
    KEY idx_reserva_cliente (cliente_id),
    CONSTRAINT fk_reservas_auto FOREIGN KEY (auto_id) REFERENCES autos (id),
    CONSTRAINT fk_reservas_cliente FOREIGN KEY (cliente_id) REFERENCES usuarios (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS pagos (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reserva_id BIGINT NOT NULL,
    monto DECIMAL(12,2) NOT NULL,
    metodo VARCHAR(20) NOT NULL,
    tipo VARCHAR(20) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    telefono_origen VARCHAR(20) NULL,
    codigo_operacion VARCHAR(40) NULL,
    registrado_en DATETIME(6) NOT NULL,
    confirmado_en DATETIME(6) NULL,     -- fecha en que se confirmó o rechazó
    registrado_por VARCHAR(60) NULL,    -- quién registró el pago (cliente o trabajador)
    detalle VARCHAR(120) NULL,          -- pago en línea: "VISA **** 1111" o "PayPal correo" (nunca el número completo)
    procesado_por VARCHAR(60) NULL,     -- quién lo confirmó o rechazó (trabajador, cliente vía pasarela o SISTEMA)
    observacion VARCHAR(200) NULL,      -- motivo del rechazo o forma de verificación
    PRIMARY KEY (id),
    KEY idx_pagos_reserva (reserva_id),
    KEY idx_pago_reserva_estado (reserva_id, estado),
    CONSTRAINT uk_pagos_codigo_operacion UNIQUE (codigo_operacion),
    CONSTRAINT fk_pagos_reserva FOREIGN KEY (reserva_id) REFERENCES reservas (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS devoluciones (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reserva_id BIGINT NOT NULL,
    pago_id BIGINT NULL,
    monto DECIMAL(12,2) NOT NULL,
    metodo VARCHAR(20) NOT NULL,
    telefono_destino VARCHAR(20) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    registrado_en DATETIME(6) NOT NULL,
    completado_en DATETIME(6) NULL,
    completado_por VARCHAR(60) NULL,
    codigo_operacion VARCHAR(60) NULL,  -- evidencia: código del Yape enviado o del reembolso en la pasarela
    PRIMARY KEY (id),
    KEY idx_devoluciones_reserva (reserva_id),
    KEY idx_devoluciones_pago (pago_id),
    CONSTRAINT fk_devoluciones_reserva FOREIGN KEY (reserva_id) REFERENCES reservas (id),
    CONSTRAINT fk_devoluciones_pago FOREIGN KEY (pago_id) REFERENCES pagos (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS mantenimientos (
    id BIGINT NOT NULL AUTO_INCREMENT,
    auto_id BIGINT NOT NULL,
    descripcion VARCHAR(500) NOT NULL,
    fecha_inicio DATE NOT NULL,
    fecha_fin DATE NULL,
    estado VARCHAR(20) NOT NULL,
    registrado_en DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_mantenimiento_auto (auto_id),
    CONSTRAINT fk_mantenimiento_auto FOREIGN KEY (auto_id) REFERENCES autos (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Comprobantes electrónicos: una boleta por cada pago confirmado y una nota de crédito por cada devolución.
CREATE TABLE IF NOT EXISTS comprobantes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tipo VARCHAR(20) NOT NULL,                 -- BOLETA o NOTA_CREDITO
    serie VARCHAR(4) NOT NULL,                 -- B001 / BC01 (prueba) o la serie de Nubefact
    numero INT NOT NULL,                       -- correlativo sin saltos dentro de la serie
    fecha_emision DATE NOT NULL,
    pago_id BIGINT NOT NULL,
    reserva_id BIGINT NOT NULL,
    cliente_id BIGINT NOT NULL,
    cliente_documento VARCHAR(15) NOT NULL,
    cliente_nombre VARCHAR(160) NOT NULL,
    cliente_direccion VARCHAR(200) NULL,
    descripcion VARCHAR(250) NOT NULL,
    gravada DECIMAL(12,2) NOT NULL,            -- total / 1.18
    igv DECIMAL(12,2) NOT NULL,                -- total - gravada
    total DECIMAL(12,2) NOT NULL,
    estado VARCHAR(20) NOT NULL,               -- PENDIENTE, EMITIDO, ACEPTADO, RECHAZADO, ERROR
    proveedor VARCHAR(30) NOT NULL,            -- PRUEBA o NUBEFACT
    enlace_pdf VARCHAR(500) NULL,
    hash VARCHAR(100) NULL,
    cadena_qr VARCHAR(500) NULL,
    mensaje VARCHAR(500) NULL,
    referencia_id BIGINT NULL,                 -- en una nota de crédito: la boleta que anula
    creado_en DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_comprobante_serie_numero UNIQUE (tipo, serie, numero),
    KEY idx_comprobante_pago (pago_id),
    KEY idx_comprobante_cliente (cliente_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Bitácora de cada reserva: qué pasó, cuándo, quién lo hizo y cómo cambió el estado. Solo se insertan filas.
CREATE TABLE IF NOT EXISTS historial_reservas (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reserva_id BIGINT NOT NULL,
    fecha DATETIME(6) NOT NULL,
    accion VARCHAR(30) NOT NULL,
    estado_anterior VARCHAR(30) NULL,
    estado_nuevo VARCHAR(30) NULL,
    usuario VARCHAR(60) NOT NULL,
    detalle VARCHAR(300) NULL,
    PRIMARY KEY (id),
    KEY idx_historial_reserva (reserva_id, fecha),
    CONSTRAINT fk_historial_reserva FOREIGN KEY (reserva_id) REFERENCES reservas (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Comprobacion: al importar por primera vez, debe mostrar 8 tablas.
SHOW TABLES;

-- ============================================================
-- DATOS DE DEMOSTRACIÓN (generados por el propio sistema al arrancar)
-- ============================================================
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- usuarios
DELETE FROM `usuarios`;
INSERT INTO `usuarios` (`id`, `activo`, `apellidos`, `correo`, `creado_en`, `direccion`, `documento`, `nombres`, `password_hash`, `rol`, `telefono`, `username`) VALUES (1, 1, 'AutoRent', 'admin@autorent.demo', '2026-11-19 19:46:16.563882', 'Sucursal principal', '70000001', 'Administrador', '$2a$10$3ieR3jZgZRPxCmSajyOFEOqo32VABMO2FIXyzAD7.1Xe5JECZ3bcu', 'ADMIN', '999111111', 'admin');
INSERT INTO `usuarios` (`id`, `activo`, `apellidos`, `correo`, `creado_en`, `direccion`, `documento`, `nombres`, `password_hash`, `rol`, `telefono`, `username`) VALUES (2, 1, 'Recepción', 'trabajador@autorent.demo', '2026-11-19 19:46:16.693257', 'Sucursal principal', '70000002', 'Carlos', '$2a$10$MJWhpoBAAstU38wHYjuNoeYgC5Qr1MwYogziZRReZU89wMQXcT1yK', 'TRABAJADOR', '999222222', 'trabajador');
INSERT INTO `usuarios` (`id`, `activo`, `apellidos`, `correo`, `creado_en`, `direccion`, `documento`, `nombres`, `password_hash`, `rol`, `telefono`, `username`) VALUES (3, 1, 'Cliente Demo', 'cliente@autorent.demo', '2026-11-19 19:46:16.789443', 'Tacna', '70000003', 'María', '$2a$10$TWrP5Nl9zZnJELAFWmkQQeOeFDolyR/bWwfs7pdav6MIWcEMa4yoS', 'CLIENTE', '999333333', 'cliente');
INSERT INTO `usuarios` (`id`, `activo`, `apellidos`, `correo`, `creado_en`, `direccion`, `documento`, `nombres`, `password_hash`, `rol`, `telefono`, `username`) VALUES (4, 1, 'Torres Mamani', 'ana.torres@autorent.demo', '2026-11-19 19:46:16.925800', 'Tacna', '70000007', 'Ana', '$2a$10$IG6aNG0Qjwl1f5h8RbN/3eA7Kn5OV/WmWNfWmDjaCcU1XP/Jsvcgq', 'CLIENTE', '987100200', 'demo.ana');
INSERT INTO `usuarios` (`id`, `activo`, `apellidos`, `correo`, `creado_en`, `direccion`, `documento`, `nombres`, `password_hash`, `rol`, `telefono`, `username`) VALUES (5, 1, 'Quispe Flores', 'jorge.quispe@autorent.demo', '2026-11-19 19:46:17.014800', 'Tacna', '70000008', 'Jorge', '$2a$10$ZAMlMpMkeMqczoTSnxrIeejDP/.52r9058ZNBoOsug3/c4yYisXYa', 'CLIENTE', '987300400', 'demo.jorge');
ALTER TABLE `usuarios` AUTO_INCREMENT = 1;

-- autos
DELETE FROM `autos`;
INSERT INTO `autos` (`id`, `anio`, `categoria`, `color`, `creado_en`, `descripcion`, `estado`, `imagen_url`, `marca`, `modelo`, `placa`, `tarifa_diaria`) VALUES (1, 2023, 'Sedán', 'Plata', '2026-11-19 19:46:16.810203', 'Sedán cómodo para ciudad y carretera.', 'DISPONIBLE', NULL, 'Toyota', 'Corolla', 'V1A-101', 150.00);
INSERT INTO `autos` (`id`, `anio`, `categoria`, `color`, `creado_en`, `descripcion`, `estado`, `imagen_url`, `marca`, `modelo`, `placa`, `tarifa_diaria`) VALUES (2, 2022, 'Compacto', 'Blanco', '2026-11-19 19:46:16.817118', 'Vehículo económico para recorridos urbanos.', 'DISPONIBLE', NULL, 'Kia', 'Rio', 'V1B-202', 110.00);
INSERT INTO `autos` (`id`, `anio`, `categoria`, `color`, `creado_en`, `descripcion`, `estado`, `imagen_url`, `marca`, `modelo`, `placa`, `tarifa_diaria`) VALUES (3, 2024, 'Sedán', 'Negro', '2026-11-19 19:46:16.820394', 'Auto moderno con aire acondicionado.', 'DISPONIBLE', NULL, 'Hyundai', 'Accent', 'V1C-303', 135.00);
INSERT INTO `autos` (`id`, `anio`, `categoria`, `color`, `creado_en`, `descripcion`, `estado`, `imagen_url`, `marca`, `modelo`, `placa`, `tarifa_diaria`) VALUES (4, 2023, 'Hatchback', 'Rojo', '2026-11-19 19:46:16.822893', 'Compacto y fácil de estacionar.', 'DISPONIBLE', NULL, 'Suzuki', 'Swift', 'V1D-404', 100.00);
INSERT INTO `autos` (`id`, `anio`, `categoria`, `color`, `creado_en`, `descripcion`, `estado`, `imagen_url`, `marca`, `modelo`, `placa`, `tarifa_diaria`) VALUES (5, 2022, 'Camioneta', 'Gris', '2026-11-19 19:46:16.824350', 'Camioneta para viajes y carga ligera.', 'DISPONIBLE', NULL, 'Toyota', 'Hilux', 'V1E-505', 250.00);
ALTER TABLE `autos` AUTO_INCREMENT = 1;

-- reservas
DELETE FROM `reservas`;
INSERT INTO `reservas` (`id`, `creado_en`, `dias`, `estado`, `fecha_fin`, `fecha_inicio`, `observacion`, `tarifa_diaria`, `telefono_devolucion`, `total`, `auto_id`, `cliente_id`) VALUES (1, '2026-11-19 19:46:17.141950', 2, 'FINALIZADA', '2026-11-21', '2026-11-19', NULL, 135.00, '987100200', 270.00, 3, 4);
INSERT INTO `reservas` (`id`, `creado_en`, `dias`, `estado`, `fecha_fin`, `fecha_inicio`, `observacion`, `tarifa_diaria`, `telefono_devolucion`, `total`, `auto_id`, `cliente_id`) VALUES (2, '2026-11-19 19:46:17.336306', 3, 'EN_CURSO', '2026-11-22', '2026-11-19', NULL, 135.00, '987100200', 405.00, 3, 4);
INSERT INTO `reservas` (`id`, `creado_en`, `dias`, `estado`, `fecha_fin`, `fecha_inicio`, `observacion`, `tarifa_diaria`, `telefono_devolucion`, `total`, `auto_id`, `cliente_id`) VALUES (3, '2026-11-19 19:46:17.411854', 3, 'CONFIRMADA', '2026-12-02', '2026-11-29', NULL, 135.00, '987100200', 405.00, 3, 4);
INSERT INTO `reservas` (`id`, `creado_en`, `dias`, `estado`, `fecha_fin`, `fecha_inicio`, `observacion`, `tarifa_diaria`, `telefono_devolucion`, `total`, `auto_id`, `cliente_id`) VALUES (4, '2026-11-19 19:46:17.452031', 2, 'PENDIENTE_VALIDACION', '2026-12-06', '2026-12-04', NULL, 135.00, '987300400', 270.00, 3, 5);
INSERT INTO `reservas` (`id`, `creado_en`, `dias`, `estado`, `fecha_fin`, `fecha_inicio`, `observacion`, `tarifa_diaria`, `telefono_devolucion`, `total`, `auto_id`, `cliente_id`) VALUES (5, '2026-11-19 19:46:17.474484', 2, 'CANCELADA', '2026-12-11', '2026-12-09', NULL, 135.00, '987300400', 270.00, 3, 5);
ALTER TABLE `reservas` AUTO_INCREMENT = 1;

-- pagos
DELETE FROM `pagos`;
INSERT INTO `pagos` (`id`, `codigo_operacion`, `detalle`, `estado`, `metodo`, `monto`, `observacion`, `confirmado_en`, `procesado_por`, `registrado_en`, `registrado_por`, `telefono_origen`, `tipo`, `reserva_id`) VALUES (1, NULL, NULL, 'CONFIRMADO', 'EFECTIVO', 270.00, 'Recibido en mostrador', '2026-11-19 19:46:17.155101', 'trabajador', '2026-11-19 19:46:17.154998', 'trabajador', '987100200', 'ANTICIPO', 1);
INSERT INTO `pagos` (`id`, `codigo_operacion`, `detalle`, `estado`, `metodo`, `monto`, `observacion`, `confirmado_en`, `procesado_por`, `registrado_en`, `registrado_por`, `telefono_origen`, `tipo`, `reserva_id`) VALUES (2, NULL, NULL, 'CONFIRMADO', 'EFECTIVO', 405.00, 'Recibido en mostrador', '2026-11-19 19:46:17.341290', 'trabajador', '2026-11-19 19:46:17.341281', 'trabajador', '987100200', 'ANTICIPO', 2);
INSERT INTO `pagos` (`id`, `codigo_operacion`, `detalle`, `estado`, `metodo`, `monto`, `observacion`, `confirmado_en`, `procesado_por`, `registrado_en`, `registrado_por`, `telefono_origen`, `tipo`, `reserva_id`) VALUES (3, NULL, NULL, 'CONFIRMADO', 'EFECTIVO', 121.50, 'Recibido en mostrador', '2026-11-19 19:46:17.414408', 'trabajador', '2026-11-19 19:46:17.414383', 'trabajador', '987100200', 'ANTICIPO', 3);
INSERT INTO `pagos` (`id`, `codigo_operacion`, `detalle`, `estado`, `metodo`, `monto`, `observacion`, `confirmado_en`, `procesado_por`, `registrado_en`, `registrado_por`, `telefono_origen`, `tipo`, `reserva_id`) VALUES (4, 'DEMO577433', NULL, 'PENDIENTE', 'YAPE', 54.00, NULL, NULL, NULL, '2026-11-19 19:46:17.454297', 'demo.jorge', '987300400', 'ANTICIPO', 4);
INSERT INTO `pagos` (`id`, `codigo_operacion`, `detalle`, `estado`, `metodo`, `monto`, `observacion`, `confirmado_en`, `procesado_por`, `registrado_en`, `registrado_por`, `telefono_origen`, `tipo`, `reserva_id`) VALUES (5, NULL, NULL, 'CONFIRMADO', 'EFECTIVO', 135.00, 'Recibido en mostrador', '2026-11-19 19:46:17.476860', 'trabajador', '2026-11-19 19:46:17.476847', 'trabajador', '987300400', 'ANTICIPO', 5);
ALTER TABLE `pagos` AUTO_INCREMENT = 1;

-- devoluciones
DELETE FROM `devoluciones`;
INSERT INTO `devoluciones` (`id`, `codigo_operacion`, `completado_en`, `completado_por`, `estado`, `metodo`, `monto`, `registrado_en`, `telefono_destino`, `pago_id`, `reserva_id`) VALUES (1, NULL, NULL, NULL, 'PENDIENTE', 'EFECTIVO', 135.00, '2026-11-19 19:46:17.503468', '987300400', 5, 5);
ALTER TABLE `devoluciones` AUTO_INCREMENT = 1;

-- mantenimientos
DELETE FROM `mantenimientos`;
-- (sin registros)
ALTER TABLE `mantenimientos` AUTO_INCREMENT = 1;

-- comprobantes
DELETE FROM `comprobantes`;
INSERT INTO `comprobantes` (`id`, `cadena_qr`, `cliente_direccion`, `cliente_documento`, `cliente_id`, `cliente_nombre`, `creado_en`, `descripcion`, `enlace_pdf`, `estado`, `fecha_emision`, `gravada`, `hash`, `igv`, `mensaje`, `numero`, `pago_id`, `proveedor`, `referencia_id`, `reserva_id`, `serie`, `tipo`, `total`) VALUES (1, '20123456786|03|B001|1|41.19|270.00|2026-11-19|1|70000007|uMMNkWA6QMKv+xSStpLIO0ns0X91|', 'Tacna', '70000007', 4, 'ANA TORRES MAMANI', '2026-11-19 19:46:17.207220', 'Alquiler de vehículo Hyundai Accent (V1C-303), del 19/11/2026 al 21/11/2026 (2 días). Anticipo de la reserva N.° 1. Pago: Efectivo.', NULL, 'EMITIDO', '2026-11-19', 228.81, 'uMMNkWA6QMKv+xSStpLIO0ns0X91', 41.19, 'Comprobante de prueba generado por AutoRent. No fue enviado a SUNAT.', 1, 1, 'PRUEBA', NULL, 1, 'B001', 'BOLETA', 270.00);
INSERT INTO `comprobantes` (`id`, `cadena_qr`, `cliente_direccion`, `cliente_documento`, `cliente_id`, `cliente_nombre`, `creado_en`, `descripcion`, `enlace_pdf`, `estado`, `fecha_emision`, `gravada`, `hash`, `igv`, `mensaje`, `numero`, `pago_id`, `proveedor`, `referencia_id`, `reserva_id`, `serie`, `tipo`, `total`) VALUES (2, '20123456786|03|B001|2|61.78|405.00|2026-11-19|1|70000007|ScFrPCCupLi7OqLiT+2K3ICHCd2i|', 'Tacna', '70000007', 4, 'ANA TORRES MAMANI', '2026-11-19 19:46:17.359945', 'Alquiler de vehículo Hyundai Accent (V1C-303), del 19/11/2026 al 22/11/2026 (3 días). Anticipo de la reserva N.° 2. Pago: Efectivo.', NULL, 'EMITIDO', '2026-11-19', 343.22, 'ScFrPCCupLi7OqLiT+2K3ICHCd2i', 61.78, 'Comprobante de prueba generado por AutoRent. No fue enviado a SUNAT.', 2, 2, 'PRUEBA', NULL, 2, 'B001', 'BOLETA', 405.00);
INSERT INTO `comprobantes` (`id`, `cadena_qr`, `cliente_direccion`, `cliente_documento`, `cliente_id`, `cliente_nombre`, `creado_en`, `descripcion`, `enlace_pdf`, `estado`, `fecha_emision`, `gravada`, `hash`, `igv`, `mensaje`, `numero`, `pago_id`, `proveedor`, `referencia_id`, `reserva_id`, `serie`, `tipo`, `total`) VALUES (3, '20123456786|03|B001|3|18.53|121.50|2026-11-19|1|70000007|cfRaiVONZOjtROpVJBZm/uZV5rYQ|', 'Tacna', '70000007', 4, 'ANA TORRES MAMANI', '2026-11-19 19:46:17.424802', 'Alquiler de vehículo Hyundai Accent (V1C-303), del 29/11/2026 al 02/12/2026 (3 días). Anticipo de la reserva N.° 3. Pago: Efectivo.', NULL, 'EMITIDO', '2026-11-19', 102.97, 'cfRaiVONZOjtROpVJBZm/uZV5rYQ', 18.53, 'Comprobante de prueba generado por AutoRent. No fue enviado a SUNAT.', 3, 3, 'PRUEBA', NULL, 3, 'B001', 'BOLETA', 121.50);
INSERT INTO `comprobantes` (`id`, `cadena_qr`, `cliente_direccion`, `cliente_documento`, `cliente_id`, `cliente_nombre`, `creado_en`, `descripcion`, `enlace_pdf`, `estado`, `fecha_emision`, `gravada`, `hash`, `igv`, `mensaje`, `numero`, `pago_id`, `proveedor`, `referencia_id`, `reserva_id`, `serie`, `tipo`, `total`) VALUES (4, '20123456786|03|B001|4|20.59|135.00|2026-11-19|1|70000008|7JLpTCCXgSZUw1AiklIPzAVxsnAO|', 'Tacna', '70000008', 5, 'JORGE QUISPE FLORES', '2026-11-19 19:46:17.489935', 'Alquiler de vehículo Hyundai Accent (V1C-303), del 09/12/2026 al 11/12/2026 (2 días). Anticipo de la reserva N.° 5. Pago: Efectivo.', NULL, 'EMITIDO', '2026-11-19', 114.41, '7JLpTCCXgSZUw1AiklIPzAVxsnAO', 20.59, 'Comprobante de prueba generado por AutoRent. No fue enviado a SUNAT.', 4, 5, 'PRUEBA', NULL, 5, 'B001', 'BOLETA', 135.00);
INSERT INTO `comprobantes` (`id`, `cadena_qr`, `cliente_direccion`, `cliente_documento`, `cliente_id`, `cliente_nombre`, `creado_en`, `descripcion`, `enlace_pdf`, `estado`, `fecha_emision`, `gravada`, `hash`, `igv`, `mensaje`, `numero`, `pago_id`, `proveedor`, `referencia_id`, `reserva_id`, `serie`, `tipo`, `total`) VALUES (5, '20123456786|07|BC01|1|20.59|135.00|2026-11-19|1|70000008|nuOe5UZFuVG+X/oGolBxmDVJ5yIz|', 'Tacna', '70000008', 5, 'JORGE QUISPE FLORES', '2026-11-19 19:46:17.528915', 'Anulación de la boleta B001-00000004: devolución del pago de la reserva N.° 5 (cancelada).', NULL, 'EMITIDO', '2026-11-19', 114.41, 'nuOe5UZFuVG+X/oGolBxmDVJ5yIz', 20.59, 'Comprobante de prueba generado por AutoRent. No fue enviado a SUNAT.', 1, 5, 'PRUEBA', 4, 5, 'BC01', 'NOTA_CREDITO', 135.00);
ALTER TABLE `comprobantes` AUTO_INCREMENT = 1;

-- historial_reservas
DELETE FROM `historial_reservas`;
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (1, 'CREADA', 'Reserva en mostrador: Hyundai Accent (V1C-303), del 2026-11-19 al 2026-11-21, 2 día(s) x S/ 135.00 = S/ 270.00', NULL, 'CONFIRMADA', '2026-11-19 19:46:17.149597', 'trabajador', 1);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (2, 'PAGO_CONFIRMADO', 'Anticipo S/ 270.00 - Efectivo (recibido en mostrador)', NULL, NULL, '2026-11-19 19:46:17.157231', 'trabajador', 1);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (3, 'COMPROBANTE_EMITIDO', 'BOLETA DE VENTA ELECTRÓNICA B001-00000001 por S/ 270.00 (PRUEBA, emitido)', NULL, NULL, '2026-11-19 19:46:17.218419', 'SISTEMA', 1);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (4, 'ENTREGA', 'Entregado a Ana Torres Mamani. Estado del auto: Tanque lleno, 45 200 km, sin daños.', 'CONFIRMADA', 'EN_CURSO', '2026-11-19 19:46:17.270073', 'trabajador', 1);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (5, 'RECEPCION', 'Estado del auto al recibirlo: Devuelto antes de la fecha, en buen estado. Sin deuda.', 'EN_CURSO', 'FINALIZADA', '2026-11-19 19:46:17.284409', 'trabajador', 1);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (6, 'CREADA', 'Reserva en mostrador: Hyundai Accent (V1C-303), del 2026-11-19 al 2026-11-22, 3 día(s) x S/ 135.00 = S/ 405.00', NULL, 'CONFIRMADA', '2026-11-19 19:46:17.339746', 'trabajador', 2);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (7, 'PAGO_CONFIRMADO', 'Anticipo S/ 405.00 - Efectivo (recibido en mostrador)', NULL, NULL, '2026-11-19 19:46:17.344187', 'trabajador', 2);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (8, 'COMPROBANTE_EMITIDO', 'BOLETA DE VENTA ELECTRÓNICA B001-00000002 por S/ 405.00 (PRUEBA, emitido)', NULL, NULL, '2026-11-19 19:46:17.363902', 'SISTEMA', 2);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (9, 'ENTREGA', 'Entregado a Ana Torres Mamani. Estado del auto: Entrega en counter, tanque lleno.', 'CONFIRMADA', 'EN_CURSO', '2026-11-19 19:46:17.389635', 'trabajador', 2);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (10, 'CREADA', 'Reserva en mostrador: Hyundai Accent (V1C-303), del 2026-11-29 al 2026-12-02, 3 día(s) x S/ 135.00 = S/ 405.00', NULL, 'CONFIRMADA', '2026-11-19 19:46:17.413112', 'trabajador', 3);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (11, 'PAGO_CONFIRMADO', 'Anticipo S/ 121.50 - Efectivo (recibido en mostrador)', NULL, NULL, '2026-11-19 19:46:17.415676', 'trabajador', 3);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (12, 'COMPROBANTE_EMITIDO', 'BOLETA DE VENTA ELECTRÓNICA B001-00000003 por S/ 121.50 (PRUEBA, emitido)', NULL, NULL, '2026-11-19 19:46:17.427001', 'SISTEMA', 3);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (13, 'CREADA', 'Reserva web: Hyundai Accent (V1C-303), del 2026-12-04 al 2026-12-06, 2 día(s) x S/ 135.00 = S/ 270.00', NULL, 'PENDIENTE_VALIDACION', '2026-11-19 19:46:17.453258', 'demo.jorge', 4);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (14, 'PAGO_REGISTRADO', 'Anticipo S/ 54.00 - Yape (op. DEMO577433) (pendiente)', NULL, NULL, '2026-11-19 19:46:17.455567', 'demo.jorge', 4);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (15, 'CREADA', 'Reserva en mostrador: Hyundai Accent (V1C-303), del 2026-12-09 al 2026-12-11, 2 día(s) x S/ 135.00 = S/ 270.00', NULL, 'CONFIRMADA', '2026-11-19 19:46:17.475605', 'trabajador', 5);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (16, 'PAGO_CONFIRMADO', 'Anticipo S/ 135.00 - Efectivo (recibido en mostrador)', NULL, NULL, '2026-11-19 19:46:17.478263', 'trabajador', 5);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (17, 'COMPROBANTE_EMITIDO', 'BOLETA DE VENTA ELECTRÓNICA B001-00000004 por S/ 135.00 (PRUEBA, emitido)', NULL, NULL, '2026-11-19 19:46:17.492143', 'SISTEMA', 5);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (18, 'DEVOLUCION_REGISTRADA', 'Devolver S/ 135.00 por Efectivo a 987300400 (lo envía la sucursal)', NULL, NULL, '2026-11-19 19:46:17.507502', 'trabajador', 5);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (19, 'ANULADA', 'El cliente cambió la fecha de su viaje. Se devolverá S/ 135.00', 'CONFIRMADA', 'CANCELADA', '2026-11-19 19:46:17.509438', 'trabajador', 5);
INSERT INTO `historial_reservas` (`id`, `accion`, `detalle`, `estado_anterior`, `estado_nuevo`, `fecha`, `usuario`, `reserva_id`) VALUES (20, 'COMPROBANTE_EMITIDO', 'NOTA DE CRÉDITO ELECTRÓNICA BC01-00000001 por S/ 135.00 (PRUEBA, emitido)', NULL, NULL, '2026-11-19 19:46:17.530747', 'SISTEMA', 5);
ALTER TABLE `historial_reservas` AUTO_INCREMENT = 1;

SET FOREIGN_KEY_CHECKS = 1;
