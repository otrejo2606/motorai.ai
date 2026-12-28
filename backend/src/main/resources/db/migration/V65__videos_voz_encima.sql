-- add-videos-redes: voz grabada encima del video terminado.
-- timeline: segundos de cada escena del último video generado ("3.5,6.2,..."); overdub_key: la grabación de una sola
-- toma hecha mirando ese video. Con overdub_key el generador respeta los tiempos y cambia el audio y la boca.
alter table promotion.social_video
    add column timeline varchar(400),
    add column overdub_key varchar(300);
