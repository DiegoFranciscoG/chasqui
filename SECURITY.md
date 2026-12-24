# Política de seguridad

## Reportar una vulnerabilidad
No abras un issue público. Escríbeme por GitHub (perfil DiegoFranciscoG) con los pasos para
reproducir el problema. Respondo en un máximo de 7 días.

## Datos de salud
chasqui es un proyecto de portafolio y **solo debe usarse con pacientes ficticios**. No está
registrado como dispositivo médico ni ha pasado una auditoría externa.

## Modelo de amenazas

| Riesgo | Cómo se reduce |
|---|---|
| Roban o prestan el teléfono | Cada registro se guarda cifrado con AES-256-GCM; la clave vive en Android Keystore o en el Llavero de iOS |
| Alguien fotografía el QR | El QR lleva solo lo que la persona eligió mostrar; no incluye cédula, dirección ni teléfono propio |
| Cambian el contenido del QR | Firma ES256: si un solo carácter cambia, la web no muestra ningún dato |
| Alguien firma diciendo ser un hospital | Una clave que viaja dentro del QR solo vale para "declarado por el paciente" |
| Entran al servidor de enlaces | Guarda archivos ya cifrados en el teléfono; la clave viaja en el QR y nunca llega al servidor. Los identificadores y códigos se guardan como hash |
| Adivinan un enlace o su código | 256 bits en la dirección, límite de por vida de intentos fallidos y límite de peticiones por IP |
| Cambian la lista de medicinas o un reporte de ARCSA | Se descarga por HTTPS de la página del proyecto y se comprueba completa: un código mal formado o un enlace fuera de `gob.ec` la rechaza entera. No cambia nada de lo que la persona anotó |
| Alguien usa después el navegador donde se escribió una ficha | Lo escrito vive solo en la memoria de la pestaña: se borra al salir, al cerrar o a los diez minutos sin uso |
| Un QR malicioso | Límite al descomprimir (2 MB), solo HTTPS, y todo texto se muestra como texto, nunca como HTML |

## Lo que no cubre
- Un teléfono con *root* o *jailbreak*, o desbloqueado en manos de otra persona.
- Quien ya leyó un QR conserva esos datos: compartir es irreversible, y la app lo avisa.
- La firma prueba que el contenido no cambió, no que sea médicamente correcto.

## Prácticas aplicadas
- Secretos solo por variables de entorno; gitleaks y Trivy en cada push.
- Docker multietapa, imágenes con versión fija y usuario sin privilegios.
- Dependencias revisadas con Dependabot.

## Riesgos aceptados
- `tar`, dentro de SUSHI (carpeta `ig/`), tiene avisos sin versión corregida compatible. Solo se usa al
  compilar la guía, para abrir los paquetes que publica HL7, y no llega a la app, la página ni el servidor.
