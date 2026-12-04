# Gestion des etudiants — guide complet

Gestion des etudiants (Student Management) est une application organisee en
microservices Spring Boot. Elle gere les departements, les etudiants, les cours
et les inscriptions. Elle comprend une interface Angular, une API gateway, trois
services metier, MySQL, un serveur de configuration, Eureka et des outils
d'observabilite. Ce guide explique l'architecture, le demarrage local et les
tests fonctionnels et techniques.

## Sommaire

- [Architecture](#architecture)
- [Prerequis et demarrage](#prerequis-et-demarrage)
- [Services et adresses](#services-et-adresses)
- [Configurer les donnees de demonstration](#configurer-les-donnees-de-demonstration)
- [Tester le demarrage](#tester-le-demarrage)
- [Tester l'API avec Postman](#tester-lapi-avec-postman)
- [Tester les fonctionnalites metier](#tester-les-fonctionnalites-metier)
- [Tester le frontend](#tester-le-frontend)
- [Tester Prometheus et Grafana](#tester-prometheus-et-grafana)
- [Tester les traces avec Zipkin](#tester-les-traces-avec-zipkin)
- [Tester CQRS et Axon](#tester-cqrs-et-axon)
- [Page des scenarios de test](#page-des-scenarios-de-test)
- [Resilience et reprise apres panne](#resilience-et-reprise-apres-panne)
- [Repartition de charge](#repartition-de-charge)
- [Tests automatises](#tests-automatises)
- [Qualite : CI et SonarQube](#qualite--ci-et-sonarqube)
- [Fonctionner sans internet](#fonctionner-sans-internet)
- [Configuration](#configuration)
- [Depannage](#depannage)
- [Regles metier et limites](#regles-metier-et-limites)
- [Securite et production](#securite-et-production)

## Architecture

```mermaid
flowchart LR
    Browser[Navigateur] -->|4200| UI[Frontend Angular / Nginx]
    UI -->|/api/...| GW[API Gateway :8080]
    GW --> CS[Course service :8081]
    GW --> SS[Student service :8082]
    GW --> SS2[Student service, instance 2]
    GW --> ES[Enrollment service :8083]
    ES -->|Feign + Resilience4j| CS
    ES -->|Feign + Resilience4j| SS
    ES -->|Feign + Resilience4j| SS2
    SS2 --> DB
    CS --> DB[(MySQL)]
    SS --> DB
    ES --> DB
    Services[Microservices] -->|inscription et decouverte| Eureka[Eureka :8761]
    Services -->|configuration| Config[Config Server :8888]
    Prom[Prometheus :9090] -->|scrape /actuator/prometheus| Services
    Grafana[Grafana :3000] --> Prom
    Services -->|traces| Zipkin[Zipkin :9411]
    CS --> Axon[Axon Server :8024 / 8124]
```

Le navigateur utilise une seule origine, `http://localhost:4200`. Nginx
transmet les appels `/api/...` a la gateway. La gateway retire ce prefixe,
puis utilise les noms des services enregistres dans Eureka pour router :

| Prefixe API | Destination |
| ----------- | ----------- |
| `/courses`, `/cqrs/courses` | `course-service` |
| `/students`, `/departments` | `student-service` (deux instances) |
| `/enrollments` | `enrollment-service` |
| `/svc/<service>/...` | routes techniques (Actuator, `/chaos`, `/lb`) d'un service, prefixe retire |

Une inscription relie un etudiant (`student-service`) a un cours
(`course-service`) par leurs identifiants. `enrollment-service` appelle ces
deux services au moyen de Feign pour verifier qu'ils existent et pour afficher
leurs noms. Ces appels sont proteges par un retry et un circuit breaker
Resilience4j, et la gateway limite le debit (RateLimiter, 5 requetes par
seconde et par ressource). `student-service` tourne en deux instances pour
montrer la repartition de charge. Chaque service met ses donnees dans sa propre
base MySQL : `courses_db`, `students_db` ou `enrollments_db`.

| Service | Donnees |
| ------- | ------- |
| `course-service` | Cours (`Course` : nom, code unique, credits 1 a 20, description) ; modele CQRS separe (`CourseAggregate`, vue `cqrs_course_view`) |
| `student-service` | Departements (`Department` : nom unique, lieu, telephone, chef) et etudiants (`Student` : nom, prenom, email unique, telephone, date de naissance, adresse, departement) |
| `enrollment-service` | Inscriptions (`Enrollment` : date, note sur 20, statut, `studentId`, `courseId`) |

## Prerequis et demarrage

Installez Docker Desktop (avec Docker Compose), puis, depuis PowerShell, placez
vous a la racine du depot et lancez :

```powershell
Set-Location backend
Copy-Item .env.example .env
docker compose up --build -d
```

Si `.env` existe deja, ne le remplacez pas : verifiez plutot ses valeurs.
La premiere construction des images et le premier demarrage peuvent prendre
quelques minutes. Suivez ensuite l'etat des conteneurs :

```powershell
docker compose ps
docker compose logs -f
```

Pour n'afficher que les journaux d'un service :

```powershell
docker compose logs -f enrollment-service
```

Arretez les conteneurs sans supprimer les donnees MySQL avec :

```powershell
docker compose down
```

Les donnees sont conservees dans le volume `mysql-data`. Pour repartir avec une
base vide, `docker compose down -v` supprime les volumes et donc les donnees
locales. **Cette operation est destructive** ; ne l'utilisez que si vous
acceptez de perdre ces donnees. Le script `mysql/init/01-databases.sql` ne
s'execute qu'a l'initialisation d'un volume MySQL vide.

## Services et adresses

| Composant | Adresse locale | Role |
| --------- | -------------- | ---- |
| Interface Angular | <http://localhost:4200> | Ecrans de gestion des etudiants |
| Page des scenarios | <http://localhost:4200/scenarios> | Execute les scenarios de test avec resultats visuels |
| API Gateway | <http://localhost:8080> | Point d'entree HTTP de l'API |
| Course service | <http://localhost:8081> | Cours, API CQRS des cours |
| Student service | <http://localhost:8082> | Departements et etudiants |
| Student service, instance 2 | (pas de port publie) | Deuxieme instance, meme base, pour la repartition de charge |
| Enrollment service | <http://localhost:8083> | Inscriptions |
| Config Server | <http://localhost:8888> | Configuration chargee depuis `config-repo/` |
| Eureka | <http://localhost:8761> | Registre et decouverte des microservices |
| Prometheus | <http://localhost:9090> | Collecte et interrogation des metriques |
| Grafana | <http://localhost:3000> | Tableaux de bord |
| Zipkin | <http://localhost:9411> | Recherche des traces distribuees |
| Axon Server | <http://localhost:8024> | Console des composants CQRS |
| MySQL | `localhost:3307` | Bases de donnees metier (port hote 3307, configurable par `MYSQL_HOST_PORT` ; 3306 est souvent pris par un MySQL local) |

Les URL des services sont publiees pour faciliter les tests locaux. En
utilisation normale, le frontend appelle la gateway, et non les services
metier directement.

## Configurer les donnees de demonstration

Compose cree les trois bases et comptes applicatifs via
[`backend/mysql/init/01-databases.sql`](/backend/mysql/init/01-databases.sql). Les mots de
passe applicatifs et les ports internes sont definis dans `compose.yaml` et
`config-repo/`.

Dans `.env`, les options utiles au stack Compose sont :

| Variable | Valeur par defaut | Effet |
| -------- | ----------------- | ----- |
| `APP_SEED_ENABLED` | `false` sans fichier `.env` | Ajoute les exemples de donnees au demarrage si active |
| `DB_ROOT_PASSWORD` | `change-me` | Mot de passe local du compte root MySQL |

Les donnees d'exemple sont 4 departements, 12 etudiants, 8 cours (GL501 a
GL508) et 20 inscriptions (fichiers `src/main/resources/seed/*.json` de chaque
service). `enrollment-service` attend que les deux autres services aient charge
leurs donnees (20 essais, 3 s d'intervalle) avant de creer les inscriptions.

Le modele `.env.example` active les donnees d'exemple. Pour les desactiver,
definissez `APP_SEED_ENABLED=false` avant le demarrage. Le chargement de ces
donnees est reserve au profil de developpement. Les initialiseurs SQL MySQL
ne sont, eux, pas rejoues sur un volume deja initialise.

## Tester le demarrage

### 1. Verifier que les services sont sains

```powershell
docker compose ps
```

Les conteneurs metier et leurs dependances doivent afficher `healthy` apres
leur demarrage. Le frontend n'a pas de healthcheck Docker ; testez-le a
l'etape [Frontend](#tester-le-frontend).

Verifiez ensuite les endpoints Actuator :

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8081/actuator/health
Invoke-RestMethod http://localhost:8082/actuator/health
Invoke-RestMethod http://localhost:8083/actuator/health
```

Chaque resultat doit contenir `"status": "UP"`. Pour tester individuellement
le serveur de configuration et Eureka :

```powershell
Invoke-RestMethod http://localhost:8888/actuator/health
Invoke-RestMethod http://localhost:8761/actuator/health
```

Ouvrez aussi <http://localhost:8761> : le tableau de bord Eureka doit lister
les services enregistres, notamment `COURSE-SERVICE`, `STUDENT-SERVICE` (deux
instances) et `ENROLLMENT-SERVICE`.

### 2. Verifier la configuration distante

Config Server sert les fichiers du dossier `config-repo/`. Par exemple :

```powershell
Invoke-RestMethod http://localhost:8888/enrollment-service/default
```

La reponse JSON doit inclure la configuration de `enrollment-service`. Les
fichiers `application.yml` et `enrollment-service.yml` centralisent notamment
Eureka, Actuator, Feign et Resilience4j.

## Tester l'API avec Postman

Le depot fournit :

- la collection [`backend/postman/sms-api.postman_collection.json`](/backend/postman/sms-api.postman_collection.json) ;
- l'environnement exemple [`backend/postman/sms-local.postman_environment.example.json`](/backend/postman/sms-local.postman_environment.example.json).

Dans Postman, importez les deux fichiers et selectionnez l'environnement
**Student Management - Local Dev (Example)**. Sa variable `baseUrl` doit etre
`http://localhost:8080`. Les autres variables (`departmentId`, `studentId`,
`courseId`, `enrollmentId`, `cqrsCourseId`) sont des exemples : remplacez-les
par des identifiants renvoyes par votre instance.

La collection a sept dossiers : documentation et sante, departements,
etudiants, cours, cours CQRS, inscriptions, et resilience / repartition de
charge (pannes simulees, `/lb/whoami`, etat des circuit breakers). Commencez
par `Gateway health` et `List students`. Toutes les requetes passent par la
gateway. Aucune authentification n'est requise dans cette configuration de
developpement.

## Tester les fonctionnalites metier

Toutes les erreurs suivent le format RFC 7807 (`application/problem+json`,
champs `title`, `status`, `detail`). Une erreur de validation ajoute un champ
`errors` (champ -> message).

### Departements et etudiants

Ces ressources sont gerees par `student-service` :

```powershell
Invoke-RestMethod http://localhost:8080/departments
Invoke-RestMethod http://localhost:8080/students
Invoke-RestMethod "http://localhost:8080/students?departmentId=1"
```

Creez un etudiant (l'email doit etre unique ; `departmentId` est facultatif) :

```powershell
$body = @{
  firstName = 'Test'; lastName = 'Demo'; email = 'test.demo@fst.test'
  dateOfBirth = '2003-05-14'; departmentId = 1
} | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8080/students `
  -ContentType 'application/json' -Body $body
```

Un email deja utilise donne `409`, un departement inconnu `400`, un etudiant
inconnu `404`. Un departement qui a encore des etudiants ne peut pas etre
supprime (`409`).

### Cours

Les cours sont geres par `course-service` :

```powershell
Invoke-RestMethod http://localhost:8080/courses
Invoke-RestMethod http://localhost:8080/courses/1
```

Le code est stocke en majuscules et doit etre unique (`409` sinon) ; les
credits vont de 1 a 20.

### Inscriptions et appels entre microservices

La creation d'une inscription teste l'appel de `enrollment-service` vers
`student-service` et `course-service`. Prenez un etudiant et un cours existants
(ici l'etudiant 1 et le cours 8). Cet exemple cree une donnee ; ne l'envoyez
qu'une fois :

```powershell
$body = @{ studentId = 1; courseId = 8 } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8080/enrollments `
  -ContentType 'application/json' -Body $body
```

L'inscription retournee contient `studentName`, `courseCode` et `courseName`,
lus dans les deux autres services. La date vaut aujourd'hui et le statut
`ACTIVE` s'ils ne sont pas fournis. Un etudiant ou un cours inconnu donne
`404` ; une deuxieme inscription `ACTIVE` du meme etudiant au meme cours donne
`409`. Testez ensuite :

```powershell
Invoke-RestMethod http://localhost:8080/enrollments
Invoke-RestMethod "http://localhost:8080/enrollments?studentId=1"
Invoke-RestMethod http://localhost:8080/enrollments/1/details
```

`/details` renvoie l'inscription avec l'etudiant et le cours complets, tels
que leurs services les renvoient. Les statuts possibles sont `ACTIVE`,
`COMPLETED`, `FAILED`, `DROPPED` et `WITHDRAWN` ; la note va de 0 a 20.

### Endpoints API

Tous les chemins ci-dessous sont relatifs a `http://localhost:8080`. Les
services peuvent aussi etre testes directement sur leurs ports locaux
(8081, 8082 et 8083).

| Domaine | Endpoints |
| ------- | --------- |
| Departements | `GET/POST /departments`, `GET/PUT/DELETE /departments/{id}` |
| Etudiants | `GET/POST /students` (filtre `?departmentId=`), `GET/PUT/DELETE /students/{id}` |
| Cours | `GET/POST /courses`, `GET/PUT/DELETE /courses/{id}` |
| Cours CQRS | `POST /cqrs/courses`, `PUT /cqrs/courses/{id}` (commandes, `202`), `GET /cqrs/courses`, `GET /cqrs/courses/{id}` (requetes) |
| Inscriptions | `GET/POST /enrollments` (filtres `?studentId=` et `?courseId=`), `GET/PUT/DELETE /enrollments/{id}`, `GET /enrollments/{id}/details` |

Swagger est disponible pour chaque API metier :

- <http://localhost:8081/swagger-ui/index.html> — cours et API CQRS ;
- <http://localhost:8082/swagger-ui/index.html> — departements et etudiants ;
- <http://localhost:8083/swagger-ui/index.html> — inscriptions.

### Tester le retry et le circuit breaker

Les circuit breakers `studentClient` et `courseClient`, configures dans
[`backend/config-repo/enrollment-service.yml`](/backend/config-repo/enrollment-service.yml),
comptent les appels vers les services etudiant et cours. Un breaker s'ouvre
apres au moins cinq appels observes si au moins 50 % echouent. Une fenetre
glissante de dix appels est utilisee ; en etat ouvert, la duree d'attente est
de dix secondes. Les erreurs `404` sont ignorees par le calcul du taux d'echec.

Pour une experience locale **uniquement** :

1. Verifiez d'abord que le stack est sain et relevez un `idStudent` et un
   `idCourse` existants.
2. Arretez temporairement le service des cours :

   ```powershell
   docker compose stop course-service
   ```

3. Envoyez plusieurs fois (au moins cinq appels) une creation d'inscription.
   L'appel doit echouer avec `503` ; l'inscription n'est pas enregistree.
   La liste `GET /enrollments` reste disponible, avec `"degraded": true`.
4. Consultez les metriques `resilience4j_circuitbreaker_*` dans Prometheus ou
   le dashboard Grafana. Le nombre d'appels et le taux d'echec doivent changer ;
   chaque tentative du retry est comptee par le circuit breaker.
5. Redemarrez le service et attendez son retour a l'etat `healthy` :

   ```powershell
   docker compose start course-service
   docker compose ps
   ```

N'effectuez pas ce test sur un environnement partage ou de production. Les
delais Feign, retries et transitions du breaker peuvent rendre les appels
d'erreur plus longs que les appels normaux.

## Tester le frontend

Ouvrez <http://localhost:4200>. L'application affiche la liste des inscriptions,
chargee depuis la gateway. Essayez ensuite les ecrans Etudiants (Students),
Cours (Courses) et Departements (Departments). Verifiez qu'une liste
s'affiche, ouvrez un detail, et essayez les formulaires. Chaque liste a une zone
de recherche (sur toutes les colonnes) ; des filtres sont proposes sur les
etudiants (departement), les cours (credits) et les inscriptions (statut,
etudiant, cours). Le detail d'un etudiant montre ses inscriptions, celui d'un
cours ses etudiants inscrits, celui d'un departement ses etudiants. Si
`student-service` ou `course-service` ne repond pas, la liste des inscriptions
affiche un bandeau "degraded" et les inscriptions sans les noms.

Pour confirmer que Nginx relaie une requete a la gateway :

```powershell
Invoke-RestMethod http://localhost:4200/api/courses
```

Cette requete doit retourner les memes donnees que
`http://localhost:8080/courses`. Si vous lancez Angular hors de Docker,
depuis `frontend/` :

```powershell
npm ci
npm start
```

Le serveur Angular ecoute par defaut sur le port 4200 et son proxy
`proxy.conf.json` cible `http://localhost:8080`.

## Tester Prometheus et Grafana

Prometheus recupere les donnees de la gateway et de chaque service metier
toutes les quinze secondes sur `/actuator/prometheus`. Verifiez les cibles ici :

- <http://localhost:9090/targets> — `api-gateway`, `course-service`,
  `student-service` (deux cibles) et `enrollment-service` doivent etre `UP` ;
- <http://localhost:9090/graph> — console de requetes PromQL.

Exemples de requetes PromQL a saisir dans Prometheus :

```promql
up
```

```promql
sum by (job, uri, status) (http_server_requests_seconds_count)
```

```promql
resilience4j_circuitbreaker_state
```

Les compteurs HTTP augmentent apres des appels API. Les metriques du circuit
breaker ne sont creees qu'apres son utilisation, notamment avec le test
d'indisponibilite ci-dessus.

Grafana est provisionne avec Prometheus comme datasource et le tableau de bord
**Student management microservices**. Ouvrez directement :
<http://localhost:3000/d/sms-microservices/sms-microservices>. Si une page
de connexion apparait, les valeurs locales par defaut de l'image Grafana sont
`admin` / `admin` (Grafana peut demander de choisir un nouveau mot de passe).
Le tableau de bord comporte :

- le debit des requetes HTTP ;
- la latence moyenne HTTP ;
- le debit des reponses par code HTTP ;
- les appels du circuit breaker ;
- le taux d'echec et l'etat du circuit breaker.

Si les graphiques sont vides, generez d'abord du trafic, attendez un cycle de
scrape, puis verifiez que les cibles sont `UP` et que la datasource Prometheus
est accessible.

## Tester les traces avec Zipkin

Le sampling de tracing est configure a `1.0` en developpement. Generez des
requetes via la gateway, par exemple :

```powershell
Invoke-RestMethod http://localhost:8080/courses
Invoke-RestMethod http://localhost:8080/students
Invoke-RestMethod http://localhost:8080/enrollments
```

Ouvrez ensuite <http://localhost:9411>, choisissez un service, une periode
incluant les appels, puis cliquez sur **Find Traces**. Une trace de lecture des
inscriptions montre la gateway, `enrollment-service`, puis ses appels vers
`student-service` et `course-service` pour les noms. La liste brute des
services observes est accessible a <http://localhost:9411/api/v2/services>.

## Tester CQRS et Axon

Le service des cours expose aussi une API CQRS sous `/cqrs/courses`, distincte
des routes REST `/courses` (le modele CQRS a sa propre table de lecture). Elle
est routee par la gateway et utilise Axon Server, disponible sur
<http://localhost:8024>. Le scenario 12 de la page des scenarios l'execute.

- **Commande** : `POST /cqrs/courses` envoie une `CreateCourseCommand` a
  l'agregat `CourseAggregate`, qui verifie les regles (code et nom non vides,
  credits de 1 a 20) et emet un `CourseCreatedEvent`, stocke dans Axon Server.
- **Projection** : `CourseProjection` (`@EventHandler`) ecrit la vue de
  lecture `cqrs_course_view`.
- **Requete** : `GET /cqrs/courses/{id}` envoie une `FindCourseQuery`, traitee
  par un `@QueryHandler` de la projection.

Envoyez une commande de creation :

```powershell
$body = @{ code = 'CQ-001'; name = 'Cours CQRS'; credit = 3 } | ConvertTo-Json
$result = Invoke-RestMethod -Method Post -Uri http://localhost:8080/cqrs/courses `
  -ContentType 'application/json' -Body $body
$result.courseId
Invoke-RestMethod "http://localhost:8080/cqrs/courses/$($result.courseId)"
```

La commande repond `202 Accepted` avec `{"courseId": "..."}`. La projection
etant eventuellement coherente, reessayez la lecture apres un court delai si
l'evenement n'a pas encore ete traite (`404` en attendant). L'evenement est
visible dans la console Axon Server. `PUT /cqrs/courses/{id}` envoie une
`UpdateCourseCommand` ; une mise a jour sans changement n'emet aucun
evenement. Cette commande ajoute une donnee de test.

## Page des scenarios de test

<http://localhost:4200/scenarios> (menu **Test scenarios**) execute chaque
scenario contre le systeme reel, via la gateway, et affiche le resultat :
etapes avec code HTTP et duree, graphiques et chronologies. Une barre d'etat en
haut montre en continu l'etat de chaque service, des circuit breakers et des
pannes simulees actives, avec des liens vers Eureka, Grafana, Zipkin,
Prometheus, Axon Server et Swagger.

| # | Scenario | Ce qu'il montre |
| - | -------- | --------------- |
| 1 | CRUD via la gateway | API REST sur les departements : POST, GET, PUT, DELETE puis 404 |
| 2 | Creation d'inscription | Appels synchrones Feign enrollment -> student et course (noms reels), 404 pour un cours inconnu |
| 3 | Repartition de charge | Appels repartis sur les deux instances student (gateway et Feign) |
| 4 | RateLimiter | 12 requetes simultanees sur `/courses` : 5 acceptees, 7 refusees en 429 |
| 5 | Panne 1 : service indisponible | Retry, fallback 503 a la creation, lecture degradee |
| 6 | Panne 2 : latence > 5 s | Timeout Feign de 5 s a chaque tentative, puis 503 (~15 s) |
| 7 | Panne 3 : reponse incorrecte | JSON invalide detecte, fallback 503 |
| 8 | Panne 4 : mauvaise configuration | Noms de services errones, echec rapide, puis correction |
| 9 | Panne 5 : base de donnees arretee | Sante DOWN puis UP sans redemarrer le service |
| 10 | Circuit breaker | `courseClient` : CLOSED -> OPEN -> HALF_OPEN -> CLOSED |
| 11 | Crash et reprise | `course-service` s'arrete (code 1) et Docker le relance seul |
| 12 | CQRS | Commande -> evenement -> projection -> requete |

Les pannes 1 a 3 et le scenario 10 visent `course-service`, appele par
`enrollment-service`. Le bouton **Reset failures & breakers** desactive toutes
les pannes simulees et referme les circuit breakers. Les scenarios 2, 8 et 10
creent des inscriptions de test, aussitot supprimees ; ils choisissent un
etudiant et un cours sans inscription `ACTIVE` entre eux.

Le navigateur ne peut pas arreter un conteneur : pour le scenario 9 (et, si
vous le souhaitez, pour une vraie panne au scenario 5), la carte affiche les
commandes a taper dans `backend/` pendant que la page observe le systeme.

## Resilience et reprise apres panne

**Appels entre services.** `enrollment-service` appelle `student-service` et
`course-service` avec Feign. Chaque appel passe par un Retry (3 tentatives,
500 ms d'intervalle, uniquement pour les erreurs qu'une nouvelle tentative
peut corriger : connexion refusee, timeout, 5xx) puis par un circuit breaker.
Un `404` reste un `404` et n'est pas retente. Le timeout de lecture Feign est
de 5 s.

**Fallbacks honnetes.** Une inscription n'est jamais creee ou modifiee avec des
donnees non verifiees : si l'etudiant ou le cours ne peut pas etre lu, la
reponse est `503` avec un message clair et rien n'est enregistre. Une lecture
se degrade : la liste des inscriptions reste disponible, sans les noms, avec
`"degraded": true` (l'ecran affiche un bandeau). La liste ne fait que deux
appels distants (tous les etudiants, tous les cours), pas deux par ligne.

**RateLimiter.** La gateway applique un RateLimiter Resilience4j par ressource
(`/courses`, `/students`, `/enrollments`, ...) : 5 requetes par seconde, la
suivante recoit `429 Too Many Requests` avec un corps RFC 7807 et l'en-tete
`Retry-After`. Les appels Feign entre services ne passent pas par la gateway et
ne sont donc pas limites.

**Pannes simulees.** Chaque service metier expose `/chaos` (uniquement si
`CHAOS_ENABLED` vaut `true`, valeur par defaut en local) :

```powershell
# Latence de 6 s sur course-service, via la gateway
Invoke-RestMethod -Method Put -Uri http://localhost:8080/svc/course-service/chaos `
  -ContentType 'application/json' -Body '{"mode":"LATENCY","delayMs":6000}'
# Retour a la normale
Invoke-RestMethod -Method Delete -Uri http://localhost:8080/svc/course-service/chaos
```

Modes : `LATENCY`, `ERROR` (500), `BAD_RESPONSE` (JSON tronque),
`UNAVAILABLE` (503) ; `"misroute": true` sur `enrollment-service` lui fait
appeler `student-servce` et `course-servce`, des noms inconnus d'Eureka.
`POST /chaos/crash` arrete la JVM avec le code 1, comme un crash.

**Reprise automatique.** Tous les conteneurs ont `restart: unless-stopped` :
un service qui plante est relance par Docker, se reinscrit dans Eureka et la
gateway le route de nouveau (intervalles Eureka et LoadBalancer reduits a
quelques secondes en developpement). Si MySQL s'arrete, la sante des services
passe a `DOWN` et une requete qui a besoin de la base repond `503 Service
Unavailable` avec `"dependency": "database"` (6,5 s mesurees le 4 decembre
2026 ; le delai du pool de connexions est de 3 s) ; au retour de MySQL, le
pool se reconnecte sans redemarrer le service (requetes de nouveau en `200`
6 s apres `docker compose start mysql`). Si le processus MySQL plante, Docker
relance le conteneur tout seul ; s'il est arrete volontairement
(`docker compose stop mysql` ou `docker kill`), il faut le relancer avec
`docker compose start mysql`. Etat des circuit breakers :
`http://localhost:8083/actuator/circuitbreakers`.

## Repartition de charge

`student-service` tourne en deux instances (`student-1` et `student-2`,
service `student-service-2` dans `compose.yaml`). Les deux s'inscrivent dans
Eureka sous le meme nom. La gateway (`lb://student-service`) et le client
Feign (`@FeignClient(name = "student-service")`) choisissent une instance a
chaque appel avec **Spring Cloud LoadBalancer** (round robin). Ribbon, utilise
dans d'anciens TP, a ete retire de Spring Cloud en 2020 : ses proprietes
`ribbon.*` n'ont plus d'effet.

Chaque reponse des services metier porte l'en-tete `X-Instance-Id` :

```powershell
1..6 | ForEach-Object {
  (Invoke-WebRequest http://localhost:8080/svc/student-service/lb/whoami).Headers['X-Instance-Id']
}
Invoke-RestMethod "http://localhost:8080/svc/enrollment-service/lb/student-calls?n=10"
```

## Tests automatises

Pour construire l'interface et executer ses tests, depuis `frontend/` :

```powershell
npm ci
npm run build
npm test                 # 72 tests (Vitest)
npm run test:coverage    # memes tests avec la couverture (frontend/coverage/frontend/index.html)
```

Les tests du frontend remplacent le backend par une fausse API en memoire
(`frontend/src/testing/fake-api.ts`) : ils ouvrent les vrais ecrans (listes,
filtres, details, formulaires, suppression avec confirmation, erreurs) et
executent les 12 scenarios de test, pannes comprises.

Pour compiler et tester les microservices, Java 21 est necessaire. Depuis
`backend/`, cette commande construit la bibliotheque partagee `sms-platform`,
puis teste les six microservices (180 tests) :

```powershell
.\mvnw.cmd verify
```

`sms-platform` regroupe le code commun aux trois services metier : interrupteurs
de pannes (`/chaos`), `/lb/whoami`, en-tete `X-Instance-Id` et gestion des
erreurs RFC 7807. Chaque microservice garde son propre `pom.xml` et wrapper
Maven ; pour construire un service seul depuis son dossier, installez d'abord
la bibliotheque une fois : `.\mvnw.cmd -pl sms-platform install` (depuis
`backend/`). Les images Docker la construisent elles-memes (contexte de build
`backend/`). Les tests de demarrage des services metier
utilisent le profil `test` (base H2 en memoire, sans config-server, Eureka,
Zipkin ni Axon Server) : ils ne necessitent ni MySQL ni Docker. Les tests
couvrent les controleurs (`@WebMvcTest`), les services (avec et sans Mockito),
les mappers, l'agregat CQRS (`AggregateTestFixture` d'Axon), la projection, la
resilience des appels Feign (retry, fallback, circuit breaker, nom de service
errone), les seeders de donnees de demo et la bibliotheque `sms-platform`.

## Qualite : CI et SonarQube

Le workflow GitHub Actions [`.github/workflows/ci.yml`](/.github/workflows/ci.yml)
construit et teste le backend (avec la couverture JaCoCo) et le frontend a
chaque push et pull request, puis lance l'analyse SonarCloud si le secret
`SONAR_TOKEN` est defini. La configuration d'analyse (Java + TypeScript) est
dans [`sonar-project.properties`](/sonar-project.properties).

Pour activer SonarCloud : connectez-vous a <https://sonarcloud.io> avec GitHub,
importez le depot, desactivez l'analyse automatique (Administration > Analysis
Method), puis ajoutez le token comme secret `SONAR_TOKEN` du depot GitHub.

Solution de repli locale, sans internet : SonarQube et le scanner tournent dans
Docker (SonarQube mesure a 1,99 Gio, voir [`docs/MEMORY.md`](/docs/MEMORY.md)).

Une seule fois, avec internet :

```powershell
cd backend
docker compose --profile sonar up -d sonarqube   # telecharge l'image, http://localhost:9000
docker pull sonarsource/sonar-scanner-cli         # image du scanner
```

Puis ouvrez <http://localhost:9000>, connectez-vous (admin / admin, puis
choisissez un nouveau mot de passe), My Account > Security > Generate token
(type "Global analysis"), et copiez le token dans `backend/.env` (ignore par
Git) : `SONAR_TOKEN=squ_...`.

Ensuite, meme sans Wi-Fi, depuis la racine du depot. Arretez d'abord la stack de
demo : avec les 13 conteneurs, SonarQube et le scanner, la memoire de Docker ne
suffit pas (le moteur Docker s'est arrete une fois pendant l'analyse TypeScript).

```powershell
cd backend; docker compose stop; docker compose --profile sonar up -d sonarqube; cd ..
.\scripts\sonar-local.ps1              # build + tests + couverture, puis analyse
.\scripts\sonar-local.ps1 -SkipBuild   # analyse seule, reutilise le dernier build
```

Le resultat est sur
<http://localhost:9000/dashboard?id=yassine140903_student-management-microservices>.
Les analyses restent dans le volume `sonarqube-data` : il suffit de redemarrer le
conteneur pour les montrer. Puis relancez la stack : `cd backend; docker compose up -d`.

Nouveau code et quality gate : `sonar.projectVersion=2.0` marque la
reconstruction en Student Management. Avec la periode "previous version" de
SonarQube, le nouveau code est tout ce qui a change depuis la derniere analyse
de la version precedente : le quality gate juge donc toute la reconstruction.

Derniere analyse (4 decembre 2026, stack arretee, `.\scripts\sonar-local.ps1 -SkipBuild`
apres `.\mvnw.cmd ... verify` avec JaCoCo et `npm run test:coverage`) :

| Mesure | Resultat |
|---|---|
| Bugs, vulnerabilites, code smells, security hotspots, problemes acceptes | 0 |
| Notes fiabilite / securite / maintenabilite | A / A / A |
| Lignes de code | 7 068 |
| Couverture (tout le code, backend JaCoCo + frontend lcov) | 96,2 % |
| Duplication (tout le code) | 0,0 % (0 bloc) |
| Quality gate "Sonar way" | **passe** : couverture du nouveau code 96,7 % (minimum 80 %), duplication du nouveau code 0,0 %, nouveaux problemes 0 |

La couverture du frontend est importee depuis
`frontend/coverage/frontend/lcov-sonar.info`, ecrit par `npm run test:coverage`
(le script `frontend/scripts/lcov-for-sonar.mjs` reecrit les chemins depuis la
racine du depot). Le code plateforme commun aux services est dans la
bibliotheque `backend/sms-platform` au lieu d'etre copie dans chaque service :
la duplication est donc nulle.

## Fonctionner sans internet

Une fois prepare, tout le projet tourne sans internet : les images Docker sont
sur le PC, et le frontend embarque ses polices (Roboto et Material Icons, via
npm). Il ne charge plus rien depuis Google.

A faire une fois, avec internet :

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
cd backend
.\mvnw.cmd verify                                  # remplit ~/.m2 pour les builds hors ligne
docker compose build                              # construit toutes les images
docker compose --profile sonar pull sonarqube     # image SonarQube
docker pull sonarsource/sonar-scanner-cli         # image du scanner
cd ..\frontend; npm ci; cd ..
```

Ensuite, sans internet :

```powershell
cd backend
docker compose up -d          # SANS --build : utilise les images deja construites
.\mvnw.cmd -o verify          # tests en mode hors ligne (Maven n'utilise que ~/.m2)
```

`docker compose up --build` demande internet (telechargements Maven et npm,
verification des images de base) : construisez avant la demo. Sans internet,
SonarCloud, GitHub et Jira ne sont pas joignables (SonarQube local : voir
ci-dessus) ; le tableau de bord Axon Server tente un controle de mise a jour
qui echoue sans consequence.

## Configuration

Les principaux fichiers de configuration sont :

| Fichier | Contenu |
| ------- | ------- |
| `compose.yaml` | Images, ports, variables, volumes et ordre de demarrage |
| `config-repo/application.yml` | Eureka, Actuator et tracing partages |
| `config-repo/api-gateway.yml` | Routes HTTP de la gateway |
| `config-repo/course-service.yml` | Port, base des cours et Axon Server |
| `config-repo/student-service.yml` | Port et base des etudiants |
| `config-repo/enrollment-service.yml` | Port, base, Feign, retry et circuit breaker |
| `observability/prometheus.yml` | Cibles scrutees par Prometheus |
| `observability/grafana/provisioning/` | Datasource et chargement des dashboards |
| `observability/grafana/dashboards/` | Definition du dashboard des microservices |
| `mysql/init/01-databases.sql` | Bases et comptes MySQL initiaux |

## Depannage

### Le frontend ne repond pas

```powershell
docker compose ps
docker compose logs frontend api-gateway
Invoke-RestMethod http://localhost:8080/actuator/health
```

Attendez que la gateway et les microservices soient sains. Depuis le navigateur,
`http://localhost:4200/api/courses` permet de distinguer un probleme de proxy
d'un probleme de service.

### La gateway retourne 503 ou une route ne fonctionne pas

Verifiez que les trois services metier sont `healthy` et inscrits dans Eureka.
Consultez `docker compose logs discovery-server api-gateway course-service
student-service enrollment-service`. La gateway utilise les noms de services
Eureka, pas les adresses `localhost` a l'interieur des conteneurs.

### Les inscriptions de demonstration n'apparaissent pas

Consultez les journaux du service :

```powershell
docker compose logs --tail 200 enrollment-service
```

Le seeder des inscriptions associe chaque ligne a un etudiant (par email) et a
un cours (par code). Il attend que `student-service` et `course-service`
repondent et aient charge leurs donnees : 20 essais, 3 s d'intervalle ; chaque
essai journalise l'email ou le code encore introuvable. Ensuite il abandonne
avec un avertissement et le service demarre sans les inscriptions d'exemple.
Il ne fait rien si la base contient deja des inscriptions. Pour demarrer sans donnees de demonstration, mettez
`APP_SEED_ENABLED=false` dans `.env`, puis redemarrez les services.

### Prometheus cible un service `DOWN`

Confirmez que le service cible fonctionne, puis ouvrez
`http://localhost:9090/targets`. Depuis un conteneur, les noms cibles sont
`api-gateway`, `course-service`, `student-service`, `student-service-2` et
`enrollment-service`. L'endpoint attendu est `/actuator/prometheus`.

### Port deja utilise

Si Docker ne peut pas publier un port, identifiez le processus qui l'utilise ou
modifiez le mapping correspondant dans `compose.yaml`. Les ports principaux
sont 3307, 4200, 8080-8083, 8761, 8888, 9090, 9411 et 3000.

### Connexion MySQL refusee

Les bases et comptes sont crees lors de la premiere initialisation du volume.
Modifier `01-databases.sql` ne modifie pas un volume deja initialise. Verifiez
les journaux `docker compose logs mysql` et les identifiants applicatifs dans
`compose.yaml`. Ne supprimez pas le volume avant d'avoir sauvegarde les donnees
que vous souhaitez conserver.

## Regles metier et limites

- Codes de cours, noms de departements et emails d'etudiants sont uniques
  (sans tenir compte de la casse) : un doublon donne `409`.
- Un departement ne peut etre supprime que s'il n'a plus d'etudiants (`409`).
- Un etudiant ne peut avoir qu'une inscription `ACTIVE` a un meme cours
  (`409`) ; les inscriptions terminees (`COMPLETED`, `FAILED`, ...) restent
  dans l'historique.
- Les inscriptions gardent seulement les identifiants de l'etudiant et du
  cours. Supprimer un etudiant ou un cours ne supprime pas ses inscriptions :
  elles s'affichent ensuite sans nom (pas de cle etrangere entre bases).
- Le modele CQRS des cours (`/cqrs/courses`) est separe du CRUD `/courses` :
  un cours cree par l'un n'apparait pas dans l'autre.

## Securite et production

Ce stack est destine au developpement local. L'API est ouverte dans le profil
de developpement, les ports de bases et consoles sont publies, les mots de
passe fournis sont des exemples, et Axon Server est en mode developpeur. Ne
deployez pas cette configuration telle quelle en production. Utilisez des
secrets geres, des comptes a privileges minimaux, une authentification et une
configuration reseau adaptee ; desactivez les donnees de demonstration et
validez les endpoints Actuator que vous exposez. En particulier, les routes
techniques `/svc/<service>/...` de la gateway exposent l'Actuator et les
endpoints `/chaos` des services : definissez `CHAOS_ENABLED=false` et retirez
ces routes hors developpement.

Les six services Java tournent deja sous un utilisateur sans privileges (`app`,
uid 10001, voir les `Dockerfile`) et non sous `root` : si un service etait
compromis, l'attaquant n'aurait pas les droits root dans le conteneur
(principe du moindre privilege).
