# Los datos del núcleo se leen como recursos Java (profiles.json, facts.tsv, temas): no renombrar
# los paquetes que los cargan con getResourceAsStream.
-keeppackagenames ar.tvlimpia.**
-keep class ar.tvlimpia.core.spec.** { *; }
# kotlinx.serialization del punto de restauración.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class ar.tvlimpia.core.limpieza.** { *** Companion; kotlinx.serialization.KSerializer serializer(...); }
-dontwarn org.slf4j.**
