// Generado desde catalogs/ con "npm run catalogos". No editar.

CodeSystem: AlergenosEcCS
Id: alergenos-ec
Title: "Alérgenos que no son medicamentos"
Description: "Alimentos, insectos y materiales frecuentes. Existe porque Ecuador no es miembro de SNOMED International y sus códigos no se pueden usar aquí sin licencia."
* ^url = "https://diegofranciscog.github.io/chasqui/fhir/CodeSystem/alergenos-ec"
* ^status = #draft
* ^caseSensitive = true
* ^content = #complete
* #latex "Látex"
* #mani "Maní"
* #frutos-secos "Frutos secos"
* #mariscos "Mariscos"
* #pescado "Pescado"
* #huevo "Huevo"
* #leche "Leche de vaca"
* #soya "Soya"
* #trigo "Trigo o gluten"
* #abejas "Picadura de abeja o avispa"
* #acaros "Ácaros del polvo"
* #polen "Polen"
* #pelo-animal "Pelo de animales"
* #yodo "Yodo en la piel"

ValueSet: AlergenosEc
Id: alergenos-ec
Title: "Alérgenos"
Description: "Grupos ATC para medicamentos y códigos propios para lo demás."
* ^status = #draft
* $atc#J01C
* $atc#J01D
* $atc#J01E
* $atc#J01FA
* $atc#J01M
* $atc#J01A
* $atc#M01A
* $atc#B01AC06
* $atc#N02BB
* $atc#N02BE01
* $atc#N02A
* $atc#C09A
* $atc#C10AA
* $atc#N03A
* $atc#N01B
* $atc#V08
* $atc#A10A
* AlergenosEcCS#latex
* AlergenosEcCS#mani
* AlergenosEcCS#frutos-secos
* AlergenosEcCS#mariscos
* AlergenosEcCS#pescado
* AlergenosEcCS#huevo
* AlergenosEcCS#leche
* AlergenosEcCS#soya
* AlergenosEcCS#trigo
* AlergenosEcCS#abejas
* AlergenosEcCS#acaros
* AlergenosEcCS#polen
* AlergenosEcCS#pelo-animal
* AlergenosEcCS#yodo

ValueSet: MedicinasEc
Id: medicinas-ec
Title: "Medicinas frecuentes"
Description: "Principios activos en ATC, tomados de compras públicas y de uso común en el país. Lista de partida, no el cuadro básico completo."
* ^status = #draft
* $atc#A02AF01
* $atc#A02BA02
* $atc#A02BC01
* $atc#A02BC02
* $atc#A02BC05
* $atc#A03BB01
* $atc#A03FA01
* $atc#A03FA03
* $atc#A04AA01
* $atc#A06AD11
* $atc#A07CA00
* $atc#A07DA03
* $atc#A07EC02
* $atc#A10AB01
* $atc#A10AC01
* $atc#A10AE04
* $atc#A10BA02
* $atc#A10BB01
* $atc#A10BK03
* $atc#A11CC04
* $atc#A11CC05
* $atc#A11DB00
* $atc#A11GA01
* $atc#A12CB01
* $atc#B01AA03
* $atc#B01AC04
* $atc#B01AC06
* $atc#B01AC24
* $atc#B01AF01
* $atc#B02AA02
* $atc#B03AA07
* $atc#B03AD00
* $atc#B03BB01
* $atc#C01AA05
* $atc#C01BD01
* $atc#C01DA14
* $atc#C02AB01
* $atc#C03AA03
* $atc#C03BA04
* $atc#C03CA01
* $atc#C03DA01
* $atc#C07AA05
* $atc#C07AB02
* $atc#C07AB03
* $atc#C07AB07
* $atc#C07AG02
* $atc#C08CA01
* $atc#C08CA05
* $atc#C08DB01
* $atc#C09AA01
* $atc#C09AA02
* $atc#C09CA01
* $atc#C09CA03
* $atc#C09CA07
* $atc#C10AA01
* $atc#C10AA05
* $atc#C10AA07
* $atc#C10AB04
* $atc#D01AC01
* $atc#D01BA02
* $atc#D06AX01
* $atc#D06BA01
* $atc#D07AA02
* $atc#D07AC01
* $atc#D10AD03
* $atc#D10AE01
* $atc#D10AF01
* $atc#G01AF02
* $atc#G02CB03
* $atc#G03AA07
* $atc#G03AC08
* $atc#G03AD01
* $atc#G04BE03
* $atc#G04CA02
* $atc#H02AB02
* $atc#H02AB07
* $atc#H03AA01
* $atc#J01AA02
* $atc#J01CA04
* $atc#J01CE02
* $atc#J01CE08
* $atc#J01CF01
* $atc#J01CR02
* $atc#J01DB01
* $atc#J01DC02
* $atc#J01DD04
* $atc#J01EE01
* $atc#J01FA09
* $atc#J01FA10
* $atc#J01FF01
* $atc#J01MA02
* $atc#J01MA12
* $atc#J01XE01
* $atc#J01XX01
* $atc#J01XX08
* $atc#J02AC01
* $atc#J05AB01
* $atc#J05AH02
* $atc#J05AR10
* $atc#L01BA01
* $atc#L04AA13
* $atc#L04AX01
* $atc#M01AB05
* $atc#M01AB15
* $atc#M01AC06
* $atc#M01AE01
* $atc#M01AE02
* $atc#M01AH01
* $atc#M03BX08
* $atc#M04AA01
* $atc#M04AC01
* $atc#M05BA04
* $atc#N02AX02
* $atc#N02BB02
* $atc#N02BE01
* $atc#N03AA02
* $atc#N03AB02
* $atc#N03AE01
* $atc#N03AF01
* $atc#N03AG01
* $atc#N03AX09
* $atc#N03AX12
* $atc#N03AX14
* $atc#N03AX16
* $atc#N04AA02
* $atc#N04BA02
* $atc#N05AD01
* $atc#N05AH04
* $atc#N05AX08
* $atc#N05BA12
* $atc#N06AA09
* $atc#N06AB03
* $atc#N06AB06
* $atc#N06AB10
* $atc#P01AB01
* $atc#P01AB02
* $atc#P01BA02
* $atc#P02CA03
* $atc#P02CF01
* $atc#R01AD09
* $atc#R03AC02
* $atc#R03AK06
* $atc#R03BA01
* $atc#R03BA02
* $atc#R03BA05
* $atc#R03BB01
* $atc#R03BB04
* $atc#R03DC03
* $atc#R05CB01
* $atc#R05CB06
* $atc#R06AE07
* $atc#R06AX13
* $atc#R06AX27
* $atc#S01AA12
* $atc#S01AE03
* $atc#S01CA01
* $atc#S01EE01
* $atc#S01GX09

ValueSet: ProblemasEc
Id: problemas-ec
Title: "Problemas de salud frecuentes"
Description: "Códigos CIE-10 que un paciente suele conocer de sí mismo."
* ^status = #draft
* $cie10#A15
* $cie10#A97.0
* $cie10#B20
* $cie10#B18.1
* $cie10#C50
* $cie10#C53
* $cie10#C61
* $cie10#C16
* $cie10#C73
* $cie10#D50
* $cie10#D57
* $cie10#D66
* $cie10#E03.9
* $cie10#E05.9
* $cie10#E10
* $cie10#E11
* $cie10#E66
* $cie10#E78.0
* $cie10#E78.5
* $cie10#E79.0
* $cie10#F20
* $cie10#F31
* $cie10#F32
* $cie10#F41
* $cie10#F84.0
* $cie10#G20
* $cie10#G30
* $cie10#G35
* $cie10#G40
* $cie10#G43
* $cie10#H40
* $cie10#I05
* $cie10#I10
* $cie10#I20
* $cie10#I25
* $cie10#I48
* $cie10#I50
* $cie10#I63
* $cie10#I64
* $cie10#I83
* $cie10#J30
* $cie10#J44
* $cie10#J45
* $cie10#K21
* $cie10#K29
* $cie10#K50
* $cie10#K51
* $cie10#K58
* $cie10#K74
* $cie10#K80
* $cie10#L20
* $cie10#L40
* $cie10#M06
* $cie10#M10
* $cie10#M17
* $cie10#M32
* $cie10#M54.5
* $cie10#M79.7
* $cie10#M81
* $cie10#N18
* $cie10#N20
* $cie10#N40
* $cie10#N80
* $cie10#O24
* $cie10#Q90
* $cie10#Z94.0
* $cie10#Z95.0
* $cie10#Z95.2

ValueSet: ExamenesEc
Id: examenes-ec
Title: "Exámenes frecuentes"
Description: "Códigos LOINC de control de enfermedades crónicas."
* ^status = #draft
* $loinc#4548-4
* $loinc#2345-7
* $loinc#2160-0
* $loinc#718-7
* $loinc#2093-3
* $loinc#13457-7
* $loinc#2085-9
* $loinc#2571-8
* $loinc#3016-3
* $loinc#33914-3
* $loinc#6301-6
* $loinc#777-3
* $loinc#8480-6
* $loinc#8462-4
* $loinc#29463-7
* $loinc#8302-2
* $loinc#882-1

ValueSet: VacunasEc
Id: vacunas-ec
Title: "Vacunas"
Description: "Vacunas del esquema nacional, en grupos ATC."
* ^status = #draft
* $atc#J07AL02
* $atc#J07AM51
* $atc#J07AN01
* $atc#J07BB02
* $atc#J07BC01
* $atc#J07BD52
* $atc#J07BF03
* $atc#J07BH01
* $atc#J07BK01
* $atc#J07BL01
* $atc#J07BM01
* $atc#J07BN01
* $atc#J07CA09
