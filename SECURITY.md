# Seguridad y privacidad

## Información sensible

Evita publicar contraseñas, enlaces privados, registros completos, datos de sesión, archivos de firma o detalles de vulnerabilidades en las incidencias. Si aparece **Report a vulnerability** en la pestaña **Security** del repositorio, usa ese canal para un reporte privado. Si la opción no está disponible, pide al responsable del proyecto un canal privado sin revelar detalles.

Para desarrollar selecciona `productionDebug`. Mantén la firma de distribución fuera del repositorio y guarda sus contraseñas por separado. Revisa con cuidado los archivos seleccionados para subir. El archivo `.gitignore` ayuda al usar Git localmente, pero no revisa el contenido de un ZIP ni retira archivos que ya se publicaron.

## Sensitive information

Keep passwords, private links, full logs, session data, signing material and vulnerability details out of public issues. Use **Report a vulnerability** under **Security** if available. Otherwise ask the maintainer for a private channel without disclosing the details.

Use `productionDebug` for local development. Keep distribution signing keys outside the repository and store their passwords separately. Review files before uploading them. Git ignore rules cannot inspect ZIP contents or remove previously published files.
