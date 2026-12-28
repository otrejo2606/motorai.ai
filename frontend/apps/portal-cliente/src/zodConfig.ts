import { z } from 'zod';

// zod 4 prueba new Function() para compilar validadores más rápidos; la CSP no permite eval (script-src sin
// 'unsafe-eval') y el intento queda como violación en la consola. Sin JIT, zod valida igual.
z.config({ jitless: true });
