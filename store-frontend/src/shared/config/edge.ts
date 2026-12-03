/**
 * true en el build de la app instalada (caja con base local que sincroniza con la nube).
 * Se fija en build time: NEXT_PUBLIC_KODA_EDGE=1.
 */
export const IS_EDGE = process.env.NEXT_PUBLIC_KODA_EDGE === "1";
