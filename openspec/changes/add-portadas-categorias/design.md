# Diseño · add-portadas-categorias

## D1. Carpetas, no subdominios
Las portadas son rutas del portal (`/motos`…). Un subdominio separaría cookies de sesión, canónicas y analítica; si se
quiere un atajo para publicidad, el DNS o el balanceador puede redirigir `motos.motoriacr.com` a `/motos`.

## D2. Configuración por categoría
`pages/categorias/categoryLandings.ts` describe cada portada: filtros base (`category`, `bodyTypes` o `fuels`),
subtipos (filtro + valores de faceta que suman su conteo), atajos, segundo campo del buscador (mínimo numérico del API
o marca), precios máximos por moneda, venta cruzada y foto con crédito. Un atajo reemplaza la lista que toca
(`{ ...base, ...patch }`), así «Microbús 15+» en comerciales busca solo microbuses.

| Portada | Base | Segundo campo | Subtipos |
| --- | --- | --- | --- |
| /motos | `category=MOTORCYCLE` | cilindrada mínima (`minDisplacement`) | deportiva, naked, doble propósito/enduro, touring/crucero, scooter |
| /comerciales | `bodyType` TRUCK, MICROBUS, VAN, PICKUP | carga mínima (`minCargoCapacityKg`) | camión, pickup, panel, microbús |
| /electricos | `fuel` ELECTRIC, PLUG_IN_HYBRID, HYBRID | marca (`make`) | eléctrico, híbrido enchufable, híbrido |
| /cuadraciclos | `category=ATV` | marca | quad, UTV |
| /casas-rodantes | `category=RV` | plazas mínimas (`minSeats`) | motorhome, camper van, caravana |
| /suv-4x4 | `bodyType=SUV` | plazas mínimas | 4x4 con y sin reductora, AWD, 4x2 (`drivetrain`) |

## D3. Cifras reales
Las cifras del hero son `total`, `certificationLevels[AI_INSPECTED]` y marcas con anuncios de la faceta con los
filtros base; los conteos de subtipo suman la faceta disyuntiva de su grupo. Sin anuncios no se muestran ceros: la
sección «recién publicados» invita a publicar.

## D4. Fotos
Fotos de Wikimedia Commons con licencia libre comercial (autor y licencia leídos de su página de archivo), reducidas,
sin metadatos y con placas difuminadas; las de comerciales, eléctricos y cuadraciclos se extienden a la izquierda con
un fondo oscuro para dejar el vehículo a la derecha del titular. En móvil la foto ocupa la franja de arriba. Crédito
con enlace en cada hero y tarjeta; sin foto confirmada, la portada usa el degradado de la marca.
