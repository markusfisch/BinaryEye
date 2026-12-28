package de.markusfisch.android.binaryeye.content

// From the "Spécifications Techniques" of 2D-Doc by France Titres, version
// 3.3.9. The names aren't translated because they are on the documents.

// How the value of a field is encoded.
internal enum class TwoDDocEncoding(val symbol: String) {
	TEXT(""),

	// Digits in the order of a French date, time or both.
	DATE("D"),
	TIME("T"),

	// Hexadecimal number of days since the year 2000.
	DAYS("J"),
	BOOLEAN("B"),
	HEXADECIMAL("H"),
	BASE36("Z"),
	BASE32("U")
}

internal data class TwoDDocField(
	val encoding: TwoDDocEncoding,
	// Null if there's a separator after the value.
	val length: Int?,
	// There's no separator after values of this length.
	val maxLength: Int?,
	val name: String
)

private const val ANY_LENGTH = '*'

internal val twoDDocFields: Map<String, TwoDDocField> by lazy {
	FIELDS.trim().lines().associate { line ->
		val (id, format, name) = line.split(' ', limit = 3)
		val symbol = format.takeWhile { it.isLetter() }
		id to TwoDDocField(
			TwoDDocEncoding.entries.first { it.symbol == symbol },
			format.trimStart { it.isLetter() }.toIntOrNull(),
			format.substringAfter(ANY_LENGTH, "").toIntOrNull(),
			name
		)
	}
}

internal val twoDDocTypes: Map<String, String> by lazy {
	TYPES.trim().lines().associate {
		it.substringBefore(' ') to it.substringAfter(' ')
	}
}

// Code, name for the person who has the document, and for the issuer.
private const val TYPES = """
00 Justificatif de domicile
01 Justificatif de domicile: Facture
02 Justificatif de domicile: Avis de taxe d’habitation
03 Justificatif de domiciliation bancaire: Relevé d’identité bancaire
04 Justificatif de ressources: Avis d’impôt sur les Revenus
05 Justificatif de domiciliation bancaire: Relevé d’identité SEPAmail
06 Justificatif de ressources: Bulletin de salaire
07 Justificatif d’identité: Titre d’identité
08 Justificatif d’identité: MRZ
09 Justificatif fiscal: Facture étendue
10 Justificatif d’emploi: Contrat de travail
11 Justificatif de ressources: Relevé de compte
12 Justificatif juridique/judiciaire: Acte d’huissier
13 Justificatif d’identité: Document étranger
14 Justificatif de véhicule: Attestation DICEM
15 Justificatif d’emploi: Attestation de décision favorable d’une demande d’autorisation de travail
16 Justificatif d’Asile: Attestation de Demande d’Asile
17 Justificatif d’Asile: Attestation de fin de droit à l’allocation pour demandeur d’asile (ADA)
18 Justificatif de ressources: Avis de Situation Déclarative à l’Impôt sur les Revenus
19 Justificatif fiscal: Déclarations de dons
20 Justificatif fiscal: Déclarations de cession de droits sociaux
21 Justificatif fiscal: Attestation 2041-ASK
22 Justificatif juridique/judiciaire: Carte Européenne d’Arme à Feu (CEAF)
23 Justificatif de santé: Certificat de Preuve de Vie
24 Justificatif de ressources: Avis de Situation Déclarative à l’Impôt sur les Revenus (V2)
25 Justificatif d’emploi: Autorisation de Travail – AES Métier en Tension
26 Certificat de conformité: Certificat de conformité sûreté aéroportuaire
27 Justificatif de ressources: Avis de Situation Déclarative à l’Impôt sur les Revenus (V3)
28 Justificatif de ressources: Avis d’impôt sur les Revenus (V2)
29 Justificatif d’emploi: Attestation d’Activité Professionnelle
A0 Justificatif de véhicule: Certificat de qualité de l’air
A1 Justificatif permis de conduire: Courrier Permis à points
A2 Justificatif de santé: Carte Mobilité Inclusion
A3 Justificatif d’activité: Macaron VTC
A4 Justificatif médical: Certificat de décès
A5 Justificatif d’activité: Carte T3P
A6 Justificatif d’activité: Carte Professionnelle Sapeur-Pompier
A7 Justificatif de véhicule: Certificat de qualité de l’air (V2)
A8 Certificat d’immatriculation: Certificat de cession électronique
A9 Justificatif d’activité: Permis de chasser
AA Justificatif permis de conduire: Arrêtés Permis de conduire
AB Justificatif permis de conduire: Relevé d’Information Permis de Conduire
AC Justificatif d’activité: Licence de conducteur de train
AD Justificatif permis de conduire: Certificat de réussite à l’Examen du Permis de Conduire (CEPC)
AE Justificatif médical: Certificat de décès V2
B0 Justificatif académique: Diplôme
B1 Justificatif académique: Attestation de Versement de la Contribution à la Vie Etudiante
B2 Résultats des tests virologiques: Test COVID
B3 Résultats des tests virologiques: Titrage antirabique
B4 Justificatif académique: Traduction Certifiée
C1 Autorisations douanière: Renseignement Tarifaire Contraignant
C2 Autorisations douanière: Accord Préalable pour le transfert d’armes
C3 Autorisations douanière: Permis de transfert d’armes à feu et de munitions
C4 Autorisations douanière: Autorisation d’importation de matériels de guerre
C5 Autorisations douanière: Licence d’exportation d’armes à feu
C6 Autorisations douanière: Agrément de transfert d’armes à feu et de munitions
C7 Autorisations douanière: Bon de livraison
C8 Autorisations douanière: Bon de livraison V2
C9 Caducée Infirmier
L1 Attestation Vaccinale
id ’Unknown ’ + id: Unknown
"""

// Identifier, symbol of the encoding with the length, and name. An asterisk
// is for texts of any length, up to the number behind it.
private const val FIELDS = """
01 * Identifiant unique du document
02 * Catégorie de document
03 * Sous-catégorie de document
04 * Application de composition
05 * Version de l’application de composition
06 J4 Date de l’association entre le document et le code 2D-Doc
07 T6 Heure de l’association entre le document et le code 2D-Doc
08 J4 Date d’expiration du document
09 4 Nombre de pages du document
0A 9 Editeur du 2D-Doc
0B 9 Intégrateur du 2D-Doc
0C U URL du document
0D 36 UUID du document
10 *38 Ligne 1 de la norme adresse postale du bénéficiaire de la prestation
11 *38 Qualité et/ou titre de la personne bénéficiaire de la prestation
12 *38 Prénom de la personne bénéficiaire de la prestation
13 *38 Nom de la personne bénéficiaire de la prestation
14 *38 Ligne 1 de la norme adresse postale du destinataire de la facture
15 *38 Qualité et/ou titre de la personne destinataire de la facture
16 *38 Prénom de la personne destinataire de la facture
17 *38 Nom de la personne destinataire de la facture
18 * Numéro de la facture
19 * Numéro de client
1A * Numéro du contrat
1B * Identifiant du souscripteur du contrat
1C D8 Date d’effet du contrat
1D *16 Montant TTC de la facture
1E *30 Numéro de téléphone du bénéficiaire de la prestation
1F *30 Numéro de téléphone du destinataire de la facture
1G B1 Présence d’un co-bénéficiaire de la prestation non mentionné dans le code
1H B1 Présence d’un co-destinataire de la facture non mentionné dans le code
1I *38 Ligne 1 de la norme adresse postale du co-bénéficiaire de la prestation
1J *38 Qualité et/ou titre du co-bénéficiaire de la prestation
1K *38 Prénom du co-bénéficiaire de la prestation
1L *38 Nom du co-bénéficiaire de la prestation
1M *38 Ligne 1 de la norme adresse postale du co-destinataire de la facture
1N *38 Qualité et/ou titre du co-destinataire de la facture
1O *38 Prénom du co-destinataire de la facture
1P *38 Nom du co-destinataire de la facture
20 *38 Ligne 2 de la norme adresse postale du point de service des prestations
21 *38 Ligne 3 de la norme adresse postale du point de service des prestations
22 *38 Ligne 4 de la norme adresse postale du point de service des prestations
23 *38 Ligne 5 de la norme adresse postale du point de service des prestations
24 5 Code postal ou code cedex du point de service des prestations
25 *32 Localité de destination ou libellé cedex du point de service des prestations
26 2 Pays de service des prestations
27 *38 Ligne 2 de la norme adresse postale du destinataire de la facture
28 *38 Ligne 3 de la norme adresse postale du destinataire de la facture
29 *38 Ligne 4 de la norme adresse postale du destinataire de la facture
2A *38 Ligne 5 de la norme adresse postale du destinataire de la facture
2B 5 Code postal ou code cedex du destinataire de la facture
2C *32 Localité de destination ou libellé cedex du destinataire de la facture
2D 2 Pays du destinataire de la facture
30 *140 Qualité Nom et Prénom
31 *38 Code IBAN
32 *11 Code BIC/SWIFT
33 *30 Code BBAN
34 2 Pays de localisation du compte
35 *34 Identifiant SEPAmail (QXBAN)
36 J4 Date de début de période
37 J4 Date de fin de période
38 *11 Solde compte début de période
39 *11 Solde compte fin de période
40 13 Numéro fiscal
41 *12 Revenu fiscal de référence
42 * Situation du foyer
43 *5 Nombre de parts
44 13 Référence d’avis d’impôt
45 4 Année des revenus
46 *38 Déclarant 1
47 13 Numéro fiscal du déclarant 1
48 *38 Déclarant 2
49 13 Numéro fiscal du déclarant 2
4A D8 Date de mise en recouvrement
4B D8 Date de la déclaration
4C D8 Date d’enregistrement
4D *12 Montant du don (en €)
4E *12 Montant des droits payés (en €)
4F 15 Référence d’enregistrement
4G *38 Nom du donataire
4H *77 Nom(s) du(es) donateur(s)
4I *12 Montant Taxable (en €)
4J *12 Montant de la cession (en €)
4K *38 Nom du cessionnaire
4L *38 Nom du cédant
4M *3 Taux applicatif (en %)
4N *38 Nom et prénoms du déclarant
4O *38 Adresse du déclarant
4P 5 Code postal du déclarant
4Q *32 Commune du déclarant
4R *30 SIP gestionnaire
4S 4 Millésime
4T *30 Administration cantonale suisse
4U *38 Dénomination sociale de l’employeur
4V *10 Impôt sur le revenu net (IR)
4W *10 Reste à payer
4X *10 Retenue à la source
4Y *155 Adresse complète du domicile
4Z *10 Prélèvements sociaux nets (PS)
50 14 SIRET de l’employeur
51 6 Nombre d’heures travaillées
52 7 Cumul du nombre d’heures travaillées
53 J4 Début de période
54 J4 Fin de période
55 D8 Date de début de contrat
56 J4 Date de fin de contrat
57 D8 Date de signature du contrat
58 *11 Salaire net imposable
59 *12 Cumul du salaire net imposable
5A *11 Salaire brut du mois
5B *12 Cumul du salaire brut
5C *11 Salaire net
5D *38 Ligne 2 de la norme adresse postale de l’employeur
5E *38 Ligne 3 de la norme adresse postale de l’employeur
5F *38 Ligne 4 de la norme adresse postale de l’employeur
5G *38 Ligne 5 de la norme adresse postale de l’employeur
5H 5 Code postal ou code cedex de l’employeur
5I *32 Localité de destination ou libellé cedex de l’employeur
5J 2 Pays de l’employeur
5K *50 Identifiant Cotisant Prestations Sociales
5L *14 Numéro de SIRET ou RNA
5M *38 Dénomination sociale
5N 21 Numéro de dossier d’autorisation de travail
5O *38 Nom de l’employeur
5P *20 Prénom de l’employeur
5Q *38 Nom du déclarant
5R *20 Prénom du déclarant
5S *40 Fonction du déclarant
5T 1 Type de contrat de travail
5U *12 Durée du contrat
5V 12 Période de déclaration de contrat
5W 2 Nature du contrat
5X *38 Intitulé du poste
5Y 12 Période de rémunération
5Z *11 Montant de la rémunération pour la période
60 *60 Liste des prénoms
61 *20 Prénom
62 *38 Nom patronymique
63 *38 Nom d’usage
64 *38 Nom d’épouse/époux
65 2 Type de pièce d’identité
66 *20 Numéro de la pièce d’identité
67 2 Nationalité
68 1 Genre
69 D8 Date de naissance
6A *32 Lieu de naissance
6B 3 Département du bureau émetteur
6C 2 Pays de naissance
6D *60 Nom et prénom du père
6E *60 Nom et prénom de la mère
6F *90 Machine Readable Zone (Zone de Lecture Automatique, ZLA)
6G *38 Nom
6H *10 Civilité
6I 2 Pays émetteur
6J 1 Type de document étranger
6K 19 Numéro de la demande de document étranger
6L D8 Date de dépôt de la demande
6M *40 Catégorie du titre
6N D8 Date de début de validité
6O D8 Date de fin de validité
6P *40 Autorisation
6Q *10 Numéro d’étranger
6R 12 Numéro de visa
6S *38 Ligne 2 de l’adresse postale du domicile
6T *38 Ligne 3 de l’adresse postale du domicile
6U *38 Ligne 4 de l’adresse postale du domicile
6V *38 Ligne 5 de l’adresse postale du domicile
6W 5 Code postal ou code cedex de l’adresse postale du domicile
6X *32 Commune de l’adresse postale du domicile
6Y 2 Code pays de l’adresse postale du domicile
6Z *11 Numéro d’étranger de l’autorisation de travail
70 D12 Date et heure du décès
71 D12 Date et heure du constat de décès
72 *38 Nom du défunt
73 *60 Prénoms du défunt
74 *38 Nom de jeune fille du défunt
75 D8 Date de naissance du défunt
76 1 Genre du défunt
77 *45 Commune de décès
78 5 Code postal de la commune de décès
79 *114 Adresse du domicile du défunt
7A 5 Code postal du domicile du défunt
7B *45 Commune du domicile du défunt
7C B1 Obstacle médico-légal
7D 1 Mise en bière
7E B1 Obstacle aux soins de conservation
7F B1 Obstacle aux dons du corps
7G B1 Recherche de la cause du décès
7H H2 Délai de transport du corps
7I B1 Prothèse avec pile
7J B1 Retrait de la pile de prothèse
7K 13 Code NNC
7L 9 Code Finess de l’organisme agréé
7M *64 Identification du médecin
7N *128 Lieu de validation du certificat de décès
7O B1 Certificat de décès supplémentaire
7P 16 Identifiant du certificat
80 *38 Nom
81 *60 Prénoms
82 *20 Numéro de carte
83 *40 Organisme de tutelle
84 *40 Profession
85 17 Numéro de permis de chasser
86 12 Numéro de licence
87 *63 Assuré - Nom patronymique
88 *10 Assuré - Identifiant
89 *64 Assuré - Email
8A D8 Assuré - Date de début de campagne
8B *10 Assuré - Identifiant enquête MCE
8C *10 Vie - Identifiant du certificat d’existence
8D D14 Vie - Date émission certificat
8E B1 SMR - Indicateur remarié
8F B1 SMR - Indicateur non remarié
8G B1 SMR - Indicateur concubinage
8H B1 SMR - Indicateur PACS
8I D8 SMR - Date de mise en concubinage
8J B1 Contact - Indicateur de dématérialisation
8K *64 Contact - Email
8L *60 Liste des prénoms du traducteur
8M *38 Nom patronymique du traducteur
8N D8 Date de délivrance de la traduction
8O *12 Identifiant unique de traduction Ne Varietur
8P * Application de composition de la traduction
90 *38 Identité de l’huissier de justice
91 *38 Identité ou raison sociale du demandeur
92 *38 Identité ou raison sociale du destinataire
93 *38 Identité ou raison sociale de tiers concerné
94 *38 Intitulé de l’acte
95 *18 Numéro de l’acte
96 D8 Date de signature de l’acte
A0 2 Pays ayant émis l’immatriculation du véhicule
A1 *17 Immatriculation du véhicule
A2 *17 Marque du véhicule
A3 *17 Nom commercial du véhicule
A4 17 Numéro de série du véhicule (VIN)
A5 3 Catégorie du véhicule
A6 2 Carburant
A7 H3 Taux d’émission de CO2 du véhicule (en g/km)
A8 *12 Indication de la classe environnementale de réception CE
A9 3 Classe d’émission polluante
AA D8 Date de première immatriculation du véhicule
AB *8 Type de lettre
AC *19 N° Dossier
AD J4 Date Infraction
AE T4 Heure de l’infraction
AF Z1 Nombre de points retirés lors de l’infraction
AG Z1 Solde de points
AH *30 Numéro de la carte
AI D8 Date d’expiration initiale
AJ 13 Numéro EVTC
AK 7 Numéro de macaron
AL 11 Numéro de la carte
AM *5 Motif de sur-classement
AN 8 Kilométrage
AO 6 Numéro d’identification
AP *60 Type d’engin
AQ *25 Numéro de série
AR *35 Modèle
AS *10 Couleur dominante
AT 1 Type de propriétaire
AU *38 Ligne 2 de l’adresse postale du propriétaire
AV *38 Ligne 3 de l’adresse postale du propriétaire
AW *38 Ligne 4 de l’adresse postale du propriétaire
AX *38 Ligne 5 de l’adresse postale du propriétaire
AY 5 Code postal ou code cedex de l’adresse postale du propriétaire
AZ *32 Commune de l’adresse postale du propriétaire
B0 *60 Liste des prénoms
B1 *20 Prénom
B2 *38 Nom patronymique
B3 *38 Nom d’usage
B4 *38 Nom d’épouse/époux
B5 2 Nationalité
B6 1 Genre
B7 D8 Date de naissance
B8 *32 Lieu de naissance
B9 2 Pays de naissance
BA 1 Mention obtenue
BB *50 Numéro ou code d’identification de l’étudiant
BC *20 Numéro du diplôme
BD 1 Niveau du diplôme selon la classification CEC
BE 3 Crédits ECTS obtenus
BF H3 Année universitaire
BG 2 Type de diplôme
BH *30 Domaine
BI *30 Mention
BJ *30 Spécialité
BK 14 Numéro de l’Attestation de versement de la CVE
C0 1 Genre du vendeur
C1 *38 Nom patronymique du vendeur
C2 *20 Prénom du vendeur
C3 D12 Date et heure de la cession
C4 D8 Date de la signature du vendeur
C5 1 Genre de l’acheteur
C6 *38 Nom patronymique de l’acheteur
C7 *20 Prénom de l’acheteur
C8 *38 Ligne 4 de la norme adresse postale du domicile de l’acheteur
C9 5 Code postal ou code cedex du domicile de l’acheteur
CA *45 Commune du domicile de l’acheteur
CB 10 N° d’enregistrement
CC D12 Date et heure d’enregistrement dans le SIV
D0 17 Référence RTC
D1 *50 Nom du titulaire
D2 *20 EORI
D3 D8 Date de début de validité
D4 D8 Date de fin de validité
D5 *10 Code marchandise
D6 8 Numéro de décision
D7 D8 Date de décision
D8 2 Durée de validité
D9 D8 Date de fin de validité de la licence
DA 8 Numéro de licence
DB *50 Nom de l’expéditeur
DC *50 Prénom de l’expéditeur
DD D8 Date de naissance de l’expéditeur
DE *50 Raison sociale de l’expéditeur
DF 9 SIREN de l’expéditeur
DG 14 SIRET de l’expéditeur
DH *20 EORI de l’expéditeur
DI *30 TIN de l’expéditeur
DJ *50 Nom de l’exportateur
DK *50 Prénom de l’exportateur
DL D8 Date de naissance de l’exportateur
DM *50 Raison sociale de l’exportateur
DN 9 SIREN de l’exportateur
DO 14 SIRET de l’exportateur
DP *20 EORI de l’exportateur
DQ *50 Nom du destinataire
DR *50 Prénom du destinataire
DS D8 Date de naissance du destinataire
DT *50 Raison sociale du destinataire
DU 9 SIREN du destinataire
DV 14 SIRET du destinataire
DW *20 EORI du destinataire
DX *30 TIN du destinataire
DY 3 Nombre de lignes articles
DZ *10 Numéro du bon de livraison
E0 2 Type d’arrêtés Permis de conduire
E1 J4 Date édition du document
E2 J4 Date de fin de sanction
E3 J4 Date de notification
E4 3 Type de relevé de permis de conduire
E5 2 Etat du permis de conduire du conducteur
E6 *65 Catégories présentes de permis de conduire
E7 9 SIREN du demandeur du document
E8 D12 Date des données issues du SNCP
E9 *19 N° Dossier
EA 1 Nature épreuve
EB 5 Matricule inspecteur
EC D8 Date examen
ED * Catégorie permis
EE *100 Codes spécifiques
EF B1 Visite médicale demandée
F0 *60 Liste des prénoms
F1 *38 Nom patronymique
F2 D8 Date de naissance
F3 1 Genre
F4 *7 Code analyse
F5 1 Résultat de l’analyse
F6 D12 Date et heure du prélèvement
FA *50 Identification du laboratoire
FB *20 Numéro de dossier
FC *38 Nom du propriétaire de l’animal
FD *38 Prénom du propriétaire de l’animal
FE *10 Code postal du propriétaire de l’animal
FF *40 Ville du propriétaire de l’animal
FG 2 Pays du propriétaire de l’animal
FH *32 Espèce de l’animal
FI *38 Nom de l’animal
FJ D8 Date de naissance de l’animal
FK *20 Identification de l’animal
FL D8 Date de l’analyse
FM *11 Résultat de l’analyse
FN *50 Identification du valideur
FO *20 Qualité ou titre du valideur
FP *38 Nom du valideur
FQ *38 Prénom du valideur
FR D8 Date de la validation
FS *30 Contexte réglementaire
FT *12 Limite réglementaire du résultat
G0 2 Type de procédure
G1 2 Orientation régionale
G2 *20 Numéro d’usager
G3 D8 Date de fin des droits
G4 *10 Somme des montants versés au titre de l’ADA
G5 *45 Information de la Direction Territoriale
H0 *38 Commune de l’expéditeur
H1 2 Pays de l’expéditeur
H2 *38 Commune du destinataire
H3 2 Pays du destinataire
H4 D8 Date de départ
H5 D8 Date prévisionnelle d’arrivée
H6 *40 Numéro de plomb
H7 *53 Codes douaniers
H8 7 Nombre d’emballages articles
H9 8 Poids brut articles
HA 8 Poids net articles
HB 9 Valeur douanière articles
HC *38 But de la livraison
HD *38 Adresse de l’expéditeur
HE *38 Code postal et commune de l’expéditeur
HF *38 Adresse du destinataire
HG *38 Code postal et commune du destinataire
HH *20 Numéro d’identification du transport
HI *38 Numéro, extension et libellé de voie de l’adresse de résidence
HJ 5 Code postal de l’adresse de résidence
HK *32 Commune de l’adresse de résidence
HL 2 Code pays de l’adresse de résidence
HM *18 Numéro de la CEAF
HN D12 Date et heure d’édition
HO D8 Date d’expiration
HP 12 Numéro SIA
HQ 2 Nombre d’armes de catégorie A
HR 2 Nombre d’armes de catégorie B
HS 2 Nombre d’armes de catégorie C
I0 4 Année du caducée
I1 7 Numéro ordinal
I2 16 Mention spécifique
I3 *54 Nom d’exercice
I4 *37 Prénom d’exercice
I5 *13 Mode d’exercice
I6 11 Numéro RPPS
J0 1 Catégorie de certificat
J1 *25 Numéro de chrono
J2 *50 Référence CER
J3 *50 Distributeur/Société
J4 *38 Adresse
J5 *38 Complément d’adresse
J6 *10 Code postal
J7 *32 Ville
J8 *50 Etat
J9 2 Pays
JA 1 Catégorie de l’équipement
JB *25 Modèle équipement/Nom
JC *50 Signataire
JD *25 Version matérielle
JE * Version logicielle d’exploitation
JF *25 Version logicielle d’exploitation stations
JG *25 Version logicielle d’exploitation recheck
JH *25 Version logicielle de détection
JI *25 Algorithme de détection
JJ *25 Dimensions du tunnel (L x l en cm)
JK *25 Vitesse(s) du convoyeur (en m/s)
JL *25 Nombre/type de générateurs
JM *25 Référence de(s) générateur(s)
JN * Tension de(s) générateur(s) (en kV)
JO *25 Intensité de(s) générateur(s) (en A)
JP *100 Système d’acquisition
JQ *25 Norme atteinte
JR *100 Référence(s) bannette(s)
JS *50 Référence(s) consommables
JT *100 Domaine d’emploi
JU *25 Dimensions de la surface active (en mm)
JV *50 Caractéristiques et références du système de détection et des composants techniques
JW *25 Dimensions de la zone de passage (en mm)
JX *25 Type d’utilisation
JY *25 Nombre de vue et vue principale
JZ *25 Version logicielle TIP
K0 *25 Type d’alarme localisée
K1 *50 Equipements concernés
K2 *50 Versions logicielles concernées
K3 *25 Référence de la bibliothèque
K4 D8 Date de l’évaluation
K5 *25 Type d’image
K6 *25 Référence RESAN
K7 *25 Immatriculation CDE
K8 *50 Conducteur CDE
K9 *50 Période de validité
KA *250 Conditions particulières
KB *50 Manuel d’utilisation de l’équipement
KC *50 Manuel d’utilisation TIP
KD *50 Manuel opérateur/CONOPS option LEDS
KE *50 Manuel opérateur/CONOPS
KF *50 Procédure de vérification du bon fonctionnement
KG *50 Outil(s) de vérification du bon fonctionnement
KH *50 Manuel technique multiplexage
KI *50 Instructions d’intégration
KJ *50 Instructions d’installation
KK *50 Instructions de maintenance
L0 *80 Nom Patronymique du patient
L1 *80 Liste des prénoms du patient
L2 D8 Date de naissance du patient
L3 *30 Nom de la maladie couverte
L4 *15 Agent prophylactique
L5 *30 Nom du vaccin
L6 *30 Fabricant du vaccin
L7 1 Rang du dernier état de vaccination effectué
L8 1 Nombre de doses attendues pour un cycle complet
L9 D8 Date du dernier état du cycle de vaccination
LA 2 Etat du cycle de vaccination
"""
