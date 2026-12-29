// add-que-carro-me-alcanza: «¿Qué carro me alcanza?» en /financiamiento y el chip de la búsqueda (español, forma de
// referencia).

export const affordabilityEs = {
  title: '¿Qué carro me alcanza?',
  subtitle: 'Con la cuota, la prima y el plazo del comparador de arriba, estos son los carros publicados que le alcanzan.',
  anchor: '¿No tiene un carro en mente? Vea qué carro le alcanza',
  updating: 'Calculando…',
  form: {
    monthlyPayment: 'Otra cuota mensual (opcional)',
    monthlyPaymentInput: 'Cuota mensual en {{currency}}',
    suggested: 'Usamos la cuota de la mejor oferta de arriba: {{amount}} al mes.',
    fromComparator: 'Prima de {{down}} y plazo de {{count}} meses, del comparador de arriba.',
  },
  profile: {
    using: 'Según su perfil financiero puede pagar hasta {{amount}} al mes.',
    typeOther: 'Escribir otra cuota',
    useProfile: 'Usar mi perfil financiero',
    noProfile: 'Complete su perfil financiero y lo calculamos con su capacidad de pago.',
    complete: 'Completar mi perfil',
    signedOut: 'Inicie sesión y, con su perfil financiero, lo calculamos con su capacidad de pago.',
    signIn: 'Iniciar sesión',
  },
  result: {
    upTo: 'Le alcanza para carros de hasta {{amount}}',
    detail: 'Prima de {{down}} más un préstamo de {{loan}} a {{count}} meses: cuota de {{payment}} al mes.',
    product: 'Con {{product}} de {{bank}} al {{rate}} anual, la tasa inicial que usa el comparador.',
    none: 'Con estos valores ningún banco financia un carro. Pruebe con más prima, otra cuota u otro plazo.',
    needPayment: 'Escriba arriba el precio de un carro o aquí la cuota mensual que puede pagar.',
  },
  cars: {
    title: 'Carros publicados en su presupuesto, del más barato a su tope',
    payment: 'Cuota estimada: {{amount}} al mes',
    covered: 'La prima cubre el precio',
    fromYear: 'Solo modelos {{year}} o más nuevos: es la antigüedad que financia ese banco a {{count}} meses.',
    seeAll: 'Ver todos',
    empty: 'Todavía no hay carros publicados hasta ese precio.',
  },
  disclaimer:
    'Estimación con las condiciones que los bancos publican en Motoria: no constituye oferta y no consulta su historial crediticio. La antigüedad del vehículo, el seguro y el tipo de cambio del banco pueden cambiar el resultado.',
  searchChip: 'Dentro de mi presupuesto',
  searchChipActive: 'Dentro de mi presupuesto · hasta {{amount}}',
};
