<#
.SYNOPSIS
  Crea (o borra) en el Keycloak del demo un administrador propio con los roles ADMIN y BACKOFFICE.

.DESCRIPTION
  Opcional y solo local: así no hace falta guardar correos reales en el repositorio. Necesita el demo arriba
  (docker compose up). La clave queda como TEMPORAL: Keycloak pide cambiarla en el primer inicio de sesión.
  Usa la cuenta de administración de Keycloak del demo (admin / admin-demo, docker-compose.yml); otra con
  -KcAdminUser y -KcAdminPassword. Equivalente para Linux, macOS o Git Bash: crear-admin.sh.

.EXAMPLE
  .\crear-admin.ps1 -Correo usted@ejemplo.com
  Pide la clave temporal sin mostrarla y crea el usuario.

.EXAMPLE
  .\crear-admin.ps1 -Correo usted@ejemplo.com -Clave 'Clave-Temporal-2026'

.EXAMPLE
  .\crear-admin.ps1 -Correo usted@ejemplo.com -Borrar
#>
[CmdletBinding()]
param(
  [Parameter(Mandatory = $true)][string]$Correo,
  [string]$Clave,
  [switch]$Borrar,
  [string]$KcAdminUser = 'admin',
  [string]$KcAdminPassword = 'admin-demo'
)

$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
# La entrada estándar de docker va en UTF-8 sin BOM (en Windows PowerShell 5.1 el valor por defecto es ASCII).
$OutputEncoding = New-Object System.Text.UTF8Encoding $false

if ($Correo -notmatch '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$') {
  Write-Error "Correo no válido: $Correo"
}
$Correo = $Correo.ToLowerInvariant()
foreach ($valor in @($KcAdminUser, $KcAdminPassword)) {
  if ($valor.Contains("'")) { Write-Error 'KcAdminUser y KcAdminPassword no pueden llevar comillas simples.' }
}

# Windows PowerShell 5.1 no escapa las comillas dobles de los argumentos de programas externos: el script de bash
# viaja en base64 y se ejecuta con source, sin comillas dobles en la línea de comandos.
function Invoke-Keycloak([string]$Script, [string]$Entrada) {
  $b64 = [Convert]::ToBase64String([System.Text.Encoding]::UTF8.GetBytes(($Script -replace "`r", '')))
  $comando = "source <(printf %s $b64 | base64 -d)"
  if ($PSBoundParameters.ContainsKey('Entrada')) {
    $Entrada | docker compose exec -T keycloak bash -c $comando _ $Correo
  } else {
    docker compose exec -T keycloak bash -c $comando _ $Correo
  }
  exit $LASTEXITCODE
}

# Sesión de kcadm en un archivo temporal dentro del contenedor, borrado al terminar.
$login = @"
set -e; cfg=`$(mktemp); trap 'rm -f "`$cfg"' EXIT; kc=/opt/keycloak/bin/kcadm.sh
`$kc config credentials --config "`$cfg" --server http://localhost:8180 --realm master --user '$KcAdminUser' --password '$KcAdminPassword' >/dev/null 2>&1 ||
  { echo 'No se pudo entrar a Keycloak como $KcAdminUser (¿está el demo arriba? ¿KcAdminPassword?)' >&2; exit 1; }
"@

if ($Borrar) {
  $script = $login + @'

id=$($kc get users --config "$cfg" -r motoria -q exact=true -q username="$1" --fields id --format csv --noquotes)
[ -n "$id" ] || { echo "No existe el usuario $1" >&2; exit 1; }
$kc delete users/$id --config "$cfg" -r motoria
echo "Usuario $1 borrado."
'@
  Invoke-Keycloak $script
}

if (-not $Clave) {
  $segura = Read-Host -AsSecureString "Clave temporal para $Correo"
  $otra = Read-Host -AsSecureString 'Repita la clave'
  $Clave = [System.Net.NetworkCredential]::new('', $segura).Password
  if ($Clave -ne [System.Net.NetworkCredential]::new('', $otra).Password) { Write-Error 'Las claves no coinciden.' }
}
if ($Clave.Length -lt 8) { Write-Error 'La clave debe tener 8 caracteres o más.' }
if ($Clave -match '[\x00-\x1f\x7f]') { Write-Error 'La clave no puede tener caracteres de control.' }

# El usuario (con la clave) va por la entrada estándar: la clave no aparece en la línea de comandos del contenedor.
$usuario = [ordered]@{
  username      = $Correo
  email         = $Correo
  emailVerified = $true
  enabled       = $true
  firstName     = 'Administrador'
  lastName      = 'Demo'
  credentials   = @(@{ type = 'password'; value = $Clave; temporary = $true })
}
$json = ConvertTo-Json -InputObject $usuario -Depth 4 -Compress

$script = $login + @'

$kc create users --config "$cfg" -r motoria -f - >/dev/null
$kc add-roles --config "$cfg" -r motoria --uusername "$1" --rolename ADMIN --rolename BACKOFFICE
echo "Usuario $1 creado con ADMIN y BACKOFFICE. Clave temporal: Keycloak pedirá cambiarla al iniciar sesión."
'@
Invoke-Keycloak $script $json
