// Guarda de cambios sin guardar (diálogo al salir de un formulario) y estado visible del guardado. Trato de «usted».

export const unsavedEs = {
  dialogTitle: 'Tiene cambios sin guardar',
  dialogBody: 'Si sale ahora, los cambios que no ha guardado se pierden. ¿Qué desea hacer?',
  dialogBodyNoSave: 'Si sale ahora, los cambios que no ha guardado se pierden.',
  save: 'Guardar y salir',
  discard: 'Descartar cambios',
  keepEditing: 'Seguir editando',
  saving: 'Guardando…',
  saveFailed: 'No se pudieron guardar los cambios. Revise el formulario; sus cambios siguen aquí.',
  status: {
    dirty: 'Cambios sin guardar',
    saving: 'Guardando…',
    saved: 'Guardado',
  },
};
