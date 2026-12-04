# Achat — guide complet

Achat est une application de gestion des achats organisee en microservices
Spring Boot. Elle comprend une interface Angular, une API gateway, trois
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
- [Limites fonctionnelles](#limites-fonctionnelles)
- [Securite et production](#securite-et-production)

## Architecture

```mermaid
flowchart LR
    Browser[Navigateur] -->|4200| UI[Frontend Angular / Nginx]
    UI -->|/api/...| GW[API Gateway :8080]
    GW --> PS[Product service :8081]
    GW --> SS[Supplier service :8082]
    GW --> SS2[Supplier service, instance 2]
    GW --> PUR[Purchase service :8083]
    PUR -->|Feign + Resilience4j| PS
    PUR -->|Feign + Resilience4j| SS
    PUR -->|Feign + Resilience4j| SS2
    SS2 --> DB
    PS --> DB[(MySQL)]
    SS --> DB
    PUR --> DB
    Services[Microservices] -->|inscription et decouverte| Eureka[Eureka :8761]
    Services -->|configuration| Config[Config Server :8888]
    Prom[Prometheus :9090] -->|scrape /actuator/prometheus| Services
    Grafana[Grafana :3000] --> Prom
    Services -->|traces| Zipkin[Zipkin :9411]
    PS --> Axon[Axon Server :8024 / 8124]
```

Le navigateur utilise une seule origine, `http://localhost:4200`. Nginx
transmet les appels `/api/...` a la gateway. La gateway retire ce prefixe,
puis utilise les noms des services enregistres dans Eureka pour router :

| Prefixe API | Destination |
| ----------- | ----------- |
| `/produits`, `/stocks`, `/categories-produits` | `product-service` |
| `/fournisseurs`, `/secteurs-activite` | `supplier-service` |
| `/facture`, `/reglements`, `/operateurs` | `purchase-service` |

`purchase-service` appelle les services produit et fournisseur au moyen de
Feign. Ces appels sont proteges par un retry et un circuit breaker
Resilience4j, et la gateway limite le debit (RateLimiter, 5 requetes par
seconde et par ressource). `supplier-service` tourne en deux instances pour
montrer la repartition de charge. Chaque service met ses donnees dans sa propre
base MySQL : `products_db`, `suppliers_db` ou `purchases_db`.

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
docker compose logs -f purchase-service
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
| Interface Angular | <http://localhost:4200> | Ecrans de gestion des achats |
| API Gateway | <http://localhost:8080> | Point d'entree HTTP de l'API |
| Product service | <http://localhost:8081> | Produits, stocks, categories |
| Supplier service | <http://localhost:8082> | Fournisseurs, secteurs d'activite |
| Supplier service, instance 2 | (pas de port publie) | Deuxieme instance, meme base, pour la repartition de charge |
| Page des scenarios | <http://localhost:4200/scenarios> | Execute les scenarios de test avec resultats visuels |
| Purchase service | <http://localhost:8083> | Factures, reglements, operateurs |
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
[`mysql/init/01-databases.sql`](./mysql/init/01-databases.sql). Les mots de
passe applicatifs et les ports internes sont definis dans `compose.yaml` et
`config-repo/`.

Dans `.env`, les options utiles au stack Compose sont :

| Variable | Valeur par defaut | Effet |
| -------- | ----------------- | ----- |
| `APP_SEED_ENABLED` | `false` sans fichier `.env` | Ajoute les exemples de donnees au demarrage si active |
| `DB_ROOT_PASSWORD` | `change-me` | Mot de passe local du compte root MySQL |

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
les services enregistres, notamment `PRODUCT-SERVICE`, `SUPPLIER-SERVICE` et
`PURCHASE-SERVICE`.

### 2. Verifier la configuration distante

Config Server sert les fichiers du dossier `config-repo/`. Par exemple :

```powershell
Invoke-RestMethod http://localhost:8888/purchase-service/default
```

La reponse JSON doit inclure la configuration de `purchase-service`. Les
fichiers `application.yml` et `purchase-service.yml` centralisent notamment
Eureka, Actuator, Feign et Resilience4j.

## Tester l'API avec Postman

Le depot fournit :

- la collection [`postman/achat-api.postman_collection.json`](./postman/achat-api.postman_collection.json) ;
- l'environnement exemple [`postman/achat-local.postman_environment.example.json`](./postman/achat-local.postman_environment.example.json).

Dans Postman, importez les deux fichiers et selectionnez l'environnement
**Achat - Local Dev (Example)**. Sa variable `baseUrl` doit etre
`http://localhost:8080`. Les autres variables (`productId`, `supplierId`,
`invoiceId`, etc.) sont des exemples : remplacez-les par des identifiants
renvoyes par votre instance.

Commencez par `Health` et `List products`, puis testez les autres requetes.
Toutes les requetes de la collection passent par la gateway. Aucune
authentification n'est requise dans cette configuration de developpement.

## Tester les fonctionnalites metier

### Produits, stocks et categories

Ces ressources sont gerees par `product-service`. Testez leurs listes depuis
la gateway :

```powershell
Invoke-RestMethod http://localhost:8080/produits
Invoke-RestMethod http://localhost:8080/stocks
Invoke-RestMethod http://localhost:8080/categories-produits
```

Prenez un identifiant retourne, puis testez les details avec
`GET /produits/{id}`, `GET /stocks/{id}` ou
`GET /categories-produits/{id}`. La collection Postman contient aussi une
creation de stock et une creation de produit. Pour tester une association
produit-stock, utilisez `PUT /produits/{productId}/stock/{stockId}`.

### Fournisseurs et secteurs d'activite

Ces ressources sont gerees par `supplier-service` :

```powershell
Invoke-RestMethod http://localhost:8080/fournisseurs
Invoke-RestMethod http://localhost:8080/secteurs-activite
```

Utilisez un identifiant existant pour `GET /fournisseurs/{id}` ou pour
l'association `PUT /fournisseurs/{supplierId}/secteurs-activite/{sectorId}`.
La creation d'un fournisseur requiert aussi les details obligatoires indiques
dans [Limites fonctionnelles](#limites-fonctionnelles).

### Factures et appels entre microservices

La creation d'une facture teste aussi l'appel de `purchase-service` vers
`product-service`. Obtenez d'abord un identifiant reel depuis
`GET http://localhost:8080/produits`, puis utilisez-le dans une nouvelle
facture. Cet exemple cree une facture et une ligne ; ne l'envoyez qu'une fois
si vous ne souhaitez pas creer plusieurs donnees :

```powershell
$product = (Invoke-RestMethod http://localhost:8080/produits |
  Select-Object -First 1)
$body = @{
  dateCreationFacture = (Get-Date -Format 'yyyy-MM-dd')
  archivee = $false
  detailsFacture = @(
    @{
      qteCommandee = 1
      pourcentageRemise = 0
      produit = @{ idProduit = $product.idProduit }
    }
  )
} | ConvertTo-Json -Depth 5

Invoke-RestMethod -Method Post `
  -Uri http://localhost:8080/facture/add-facture `
  -ContentType 'application/json' `
  -Body $body
```

La facture retournee doit contenir un identifiant et un montant calcule depuis
le prix du produit. Testez ensuite :

```powershell
Invoke-RestMethod http://localhost:8080/facture/retrieve-all-factures
Invoke-RestMethod http://localhost:8080/facture/retrieve-facture/1
```

Remplacez `1` par l'identifiant de la facture creee. Les autres operations
disponibles sont listees dans [Endpoints API](#endpoints-api).

### Reglements et operateurs

```powershell
Invoke-RestMethod http://localhost:8080/reglements
Invoke-RestMethod http://localhost:8080/operateurs
```

Utilisez l'identifiant d'une facture pour tester
`GET /reglements/facture/{factureId}`. Les paiements de demonstration sont
crees avec les factures si le seeder est active.

### Endpoints API

Tous les chemins ci-dessous sont relatifs a `http://localhost:8080`. Les
services peuvent aussi etre testes directement sur leurs ports locaux
(8081, 8082 et 8083).

| Domaine | Endpoints |
| ------- | --------- |
| Stocks | `GET/POST /stocks`, `GET/PUT/DELETE /stocks/{id}` |
| Produits | `GET/POST /produits`, `GET/PUT/DELETE /produits/{id}`, `PUT /produits/{id}/stock/{stockId}` |
| Categories | `GET/POST /categories-produits`, `GET/PUT/DELETE /categories-produits/{id}` |
| Fournisseurs | `GET/POST /fournisseurs`, `GET/PUT/DELETE /fournisseurs/{id}`, `PUT /fournisseurs/{id}/secteurs-activite/{secteurId}` |
| Secteurs | `GET/POST /secteurs-activite`, `GET/PUT/DELETE /secteurs-activite/{id}` |
| Operateurs | `GET/POST /operateurs`, `GET/PUT/DELETE /operateurs/{id}` |
| Factures | `GET /facture/retrieve-all-factures`, `GET /facture/retrieve-facture/{id}`, `POST /facture/add-facture`, `PUT /facture/cancel-facture/{id}`, `GET /facture/getFactureByFournisseur/{supplierId}`, `PUT /facture/assignOperateurToFacture/{operatorId}/{invoiceId}`, `GET /facture/pourcentageRecouvrement/{startDate}/{endDate}` |
| Reglements | `GET/POST /reglements`, `GET/PUT/DELETE /reglements/{id}`, `GET /reglements/facture/{factureId}`, `GET /reglements/revenue?startDate=yyyy-MM-dd&endDate=yyyy-MM-dd` |

Swagger est disponible pour chaque API metier :

- <http://localhost:8081/swagger-ui/index.html> — produits, stocks, categories ;
- <http://localhost:8082/swagger-ui/index.html> — fournisseurs et secteurs ;
- <http://localhost:8083/swagger-ui/index.html> — factures, reglements, operateurs.

### Tester le retry et le circuit breaker

Les circuit breakers `productClient` et `supplierClient`, configures dans
[`config-repo/purchase-service.yml`](./config-repo/purchase-service.yml),
comptent les appels vers les services produit et fournisseur. Il s'ouvre apres au moins cinq
appels observes si au moins 50 % echouent. Une fenetre glissante de dix appels
est utilisee ; en etat ouvert, la duree d'attente est de dix secondes. Les
erreurs `404` du produit sont ignorees par le calcul du taux d'echec.

Pour une experience locale **uniquement** :

1. Verifiez d'abord que le stack est sain et relevez un `idProduit` existant.
2. Arretez temporairement le service produit :

   ```powershell
   docker compose stop product-service
   ```

3. Envoyez plusieurs fois (au moins cinq appels) une creation de facture avec
   un identifiant de produit reel. L'appel doit echouer, car le produit est
   indisponible ; la facture n'est pas enregistree si la lecture du produit
   echoue.
4. Consultez les metriques `resilience4j_circuitbreaker_*` dans Prometheus ou
   le dashboard Grafana. Le nombre d'appels et le taux d'echec doivent changer ;
   selon l'ordre des retries, plusieurs tentatives internes peuvent etre
   comptabilisees pour une requete HTTP.
5. Redemarrez le service et attendez son retour a l'etat `healthy` :

   ```powershell
   docker compose start product-service
   docker compose ps
   ```

N'effectuez pas ce test sur un environnement partage ou de production. Les
delais Feign, retries et transitions du breaker peuvent rendre les appels
d'erreur plus longs que les appels normaux.

## Tester le frontend

Ouvrez <http://localhost:4200>. L'application doit afficher son ecran d'accueil
et charger les factures depuis la gateway. Essayez ensuite les ecrans Produits,
Stocks, Categories, Fournisseurs, Secteurs, Operateurs et Reglements. Verifiez
qu'une liste s'affiche, ouvrez un detail, et essayez les formulaires/actions
disponibles. Chaque liste a une zone de recherche (sur toutes les colonnes) ;
des filtres sont proposes sur les factures (statut), les produits (categorie,
stock), les fournisseurs (categorie) et les stocks (niveau par rapport au
minimum). Les fonctions non prises en charge par l'API sont signalees plus
bas.

Pour confirmer que Nginx relaie une requete a la gateway :

```powershell
Invoke-RestMethod http://localhost:4200/api/produits
```

Cette requete doit retourner les memes donnees que
`http://localhost:8080/produits`. Si vous lancez Angular hors de Docker,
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

- <http://localhost:9090/targets> — `api-gateway`, `product-service`,
  `supplier-service` et `purchase-service` doivent etre `UP` ;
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
**Achat microservices**. Ouvrez directement :
<http://localhost:3000/d/achat-microservices/achat-microservices>. Si une page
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
requêtes via la gateway, par exemple :

```powershell
Invoke-RestMethod http://localhost:8080/produits
Invoke-RestMethod http://localhost:8080/fournisseurs
Invoke-RestMethod http://localhost:8080/facture/retrieve-all-factures
```

Ouvrez ensuite <http://localhost:9411>, choisissez un service, une periode
incluant les appels, puis cliquez sur **Find Traces**. Une trace de lecture de
factures peut inclure des appels de `purchase-service` vers `product-service`
pour enrichir les lignes de facture. La liste brute des services observes est
accessible a <http://localhost:9411/api/v2/services>.

## Tester CQRS et Axon

Le service produit expose aussi une API CQRS sous `/cqrs/produits`, distincte
des routes metier REST. Elle est routee par la gateway (port 8080) et reste
accessible directement sur le port 8081. Elle utilise Axon Server, disponible
sur <http://localhost:8024>. Le scenario 12 de la page des scenarios l'execute.

Envoyez une commande de creation :

```powershell
$body = @{
  codeProduit = 'CQRS-TEST-001'
  libelleProduit = 'Produit de test CQRS'
  prix = 10
} | ConvertTo-Json

$productId = Invoke-RestMethod -Method Post `
  -Uri http://localhost:8081/cqrs/produits `
  -ContentType 'application/json' `
  -Body $body

$productId
```

La commande doit repondre `202 Accepted` avec l'identifiant du produit. La
lecture de la projection est disponible a
`GET http://localhost:8081/cqrs/produits/{productId}`. La projection etant
eventuellement coherente, reessayez la lecture apres un court delai si
l'evenement n'a pas encore ete traite. Cette commande ajoute une donnee de test.

## Page des scenarios de test

<http://localhost:4200/scenarios> (menu **Test scenarios**) execute chaque
scenario contre le systeme reel, via la gateway, et affiche le resultat :
etapes avec code HTTP et duree, graphiques et chronologies. Une barre d'etat en
haut montre en continu l'etat de chaque service, des circuit breakers et des
pannes simulees actives, avec des liens vers Eureka, Grafana, Zipkin,
Prometheus, Axon Server et Swagger.

| # | Scenario | Ce qu'il montre |
| - | -------- | --------------- |
| 1 | CRUD via la gateway | API REST : POST, GET, PUT, DELETE puis 404 |
| 2 | Creation de facture | Appel synchrone Feign purchase -> product (prix reel) |
| 3 | Repartition de charge | Appels repartis sur les deux instances supplier (gateway et Feign) |
| 4 | RateLimiter | 12 requetes simultanees : 5 acceptees, 7 refusees en 429 |
| 5 | Panne 1 : service indisponible | Retry, fallback 503 a la creation, lecture degradee |
| 6 | Panne 2 : latence > 5 s | Timeout Feign de 5 s a chaque tentative, puis 503 (~15 s) |
| 7 | Panne 3 : reponse incorrecte | JSON invalide detecte, fallback 503 |
| 8 | Panne 4 : mauvaise configuration | Nom de service errone, echec rapide, puis correction |
| 9 | Panne 5 : base de donnees arretee | Sante DOWN puis UP sans redemarrer le service |
| 10 | Circuit breaker | CLOSED -> OPEN -> HALF_OPEN -> CLOSED |
| 11 | Crash et reprise | Le service s'arrete (code 1) et Docker le relance seul |
| 12 | CQRS | Commande -> evenement -> projection -> requete |

Le bouton **Reset failures & breakers** desactive toutes les pannes simulees
et referme les circuit breakers. Les scenarios 2, 8 et 10 creent des factures
de test, aussitot annulees (archivees).

Le navigateur ne peut pas arreter un conteneur : pour le scenario 9 (et, si
vous le souhaitez, pour une vraie panne au scenario 5), la carte affiche les
commandes a taper dans `backend/` pendant que la page observe le systeme.

## Resilience et reprise apres panne

**Appels entre services.** `purchase-service` appelle `product-service` et
`supplier-service` avec Feign. Chaque appel passe par un Retry (3 tentatives,
500 ms d'intervalle, uniquement pour les erreurs qu'une nouvelle tentative
peut corriger : connexion refusee, timeout, 5xx) puis par un circuit breaker.
Un `404` reste un `404` et n'est pas retente. Le timeout de lecture Feign est
de 5 s.

**Fallbacks honnetes.** Une creation de facture ne reussit jamais avec des
donnees non verifiees : si le produit ou le fournisseur ne peut pas etre lu,
la reponse est `503` avec un message clair. Une lecture se degrade : la liste
des factures reste disponible, sans le detail des produits, avec
`"degraded": true` (l'ecran de la facture affiche un bandeau).

**RateLimiter.** La gateway applique un RateLimiter Resilience4j par ressource
(`/produits`, `/facture`, ...) : 5 requetes par seconde, la suivante recoit
`429 Too Many Requests` avec un corps RFC 7807 et l'en-tete `Retry-After`. Les
appels Feign entre services ne passent pas par la gateway et ne sont donc pas
limites.

**Pannes simulees.** Chaque service metier expose `/chaos` (uniquement si
`CHAOS_ENABLED` vaut `true`, valeur par defaut en local) :

```powershell
# Latence de 6 s sur product-service, via la gateway
Invoke-RestMethod -Method Put -Uri http://localhost:8080/svc/product-service/chaos `
  -ContentType 'application/json' -Body '{"mode":"LATENCY","delayMs":6000}'
# Retour a la normale
Invoke-RestMethod -Method Delete -Uri http://localhost:8080/svc/product-service/chaos
```

Modes : `LATENCY`, `ERROR` (500), `BAD_RESPONSE` (JSON tronque),
`UNAVAILABLE` (503) ; `"misroute": true` sur `purchase-service` lui fait
appeler un nom de service errone. `POST /chaos/crash` arrete la JVM avec le
code 1, comme un crash.

**Reprise automatique.** Tous les conteneurs ont `restart: unless-stopped` :
un service qui plante est relance par Docker, se reinscrit dans Eureka et la
gateway le route de nouveau (intervalles Eureka et LoadBalancer reduits a
quelques secondes en developpement). Si MySQL s'arrete, la sante des services
passe a `DOWN` ; au retour de MySQL, le pool de connexions se reconnecte sans
redemarrer le service. Etat des circuit breakers :
`http://localhost:8083/actuator/circuitbreakers`.

## Repartition de charge

`supplier-service` tourne en deux instances (`supplier-1` et `supplier-2`,
service `supplier-service-2` dans `compose.yaml`). Les deux s'inscrivent dans
Eureka sous le meme nom. La gateway (`lb://supplier-service`) et les clients
Feign (`@FeignClient(name = "supplier-service")`) choisissent une instance a
chaque appel avec **Spring Cloud LoadBalancer** (round robin). Ribbon, utilise
dans d'anciens TP, a ete retire de Spring Cloud en 2020 : ses proprietes
`ribbon.*` n'ont plus d'effet.

Chaque reponse des services metier porte l'en-tete `X-Instance-Id` :

```powershell
1..6 | ForEach-Object {
  (Invoke-WebRequest http://localhost:8080/svc/supplier-service/lb/whoami).Headers['X-Instance-Id']
}
Invoke-RestMethod "http://localhost:8080/svc/purchase-service/lb/supplier-calls?n=10"
```

## Tests automatises

Pour construire l'interface et executer ses tests, depuis `frontend/` :

```powershell
npm ci
npm run build
npm test
```

Pour compiler et tester les microservices, Java 21 est necessaire. Depuis
`backend/`, cette commande construit et teste les six microservices :

```powershell
.\mvnw.cmd verify
```

Chaque microservice garde son propre `pom.xml` et wrapper Maven : la meme
commande fonctionne aussi depuis son dossier (par exemple
`backend/purchase-service/`). Les tests de demarrage des services metier
utilisent le profil `test` (base H2 en memoire, sans config-server, Eureka,
Zipkin ni Axon Server) : ils ne necessitent ni MySQL ni Docker.

## Qualite : CI et SonarQube

Le workflow GitHub Actions [`.github/workflows/ci.yml`](../.github/workflows/ci.yml)
construit et teste le backend (avec la couverture JaCoCo) et le frontend a
chaque push et pull request, puis lance l'analyse SonarCloud si le secret
`SONAR_TOKEN` est defini. La configuration d'analyse (Java + TypeScript) est
dans [`sonar-project.properties`](../sonar-project.properties).

Pour activer SonarCloud : connectez-vous a <https://sonarcloud.io> avec GitHub,
importez le depot, desactivez l'analyse automatique (Administration > Analysis
Method), puis ajoutez le token comme secret `SONAR_TOKEN` du depot GitHub.

Solution de repli locale, sans internet : SonarQube et le scanner tournent dans
Docker (SonarQube mesure a 1,99 Gio, voir [`docs/MEMORY.md`](../docs/MEMORY.md)).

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
cd ..rontend; npm ci; cd ..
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
| `config-repo/product-service.yml` | Port et base produit |
| `config-repo/supplier-service.yml` | Port et base fournisseur |
| `config-repo/purchase-service.yml` | Port, base, Feign, retry et circuit breaker |
| `observability/prometheus.yml` | Cibles scrutees par Prometheus |
| `observability/grafana/provisioning/` | Datasource et fournisseur de dashboards |
| `observability/grafana/dashboards/` | Definition du dashboard Achat |
| `mysql/init/01-databases.sql` | Bases et comptes MySQL initiaux |

## Depannage

### Le frontend ne repond pas

```powershell
docker compose ps
docker compose logs frontend api-gateway
Invoke-RestMethod http://localhost:8080/actuator/health
```

Attendez que la gateway et les microservices soient sains. Depuis le navigateur,
`http://localhost:4200/api/produits` permet de distinguer un probleme de proxy
d'un probleme de service.

### La gateway retourne 503 ou une route ne fonctionne pas

Verifiez que les trois services metier sont `healthy` et inscrits dans Eureka.
Consultez `docker compose logs discovery-server api-gateway product-service
supplier-service purchase-service`. La gateway utilise les noms de services
Eureka, pas les adresses `localhost` a l'interieur des conteneurs.

### `purchase-service` ne demarre pas avec les donnees de demonstration

Consultez ses journaux :

```powershell
docker compose logs --tail 200 purchase-service
```

Le seeder d'achat utilise les codes produit pour associer les lignes de facture.
Si les anciennes donnees contiennent des codes en doublon, il choisit
deterministement l'identifiant le plus petit et consigne un avertissement.
Des donnees de reference absentes (produit/fournisseur) ou une base
inaccessible empechent toujours le seed de s'executer correctement. Pour
demarrer sans inserer les donnees de demonstration, mettez
`APP_SEED_ENABLED=false` dans `.env`, puis redemarrez le service.

### Prometheus cible un service `DOWN`

Confirmez que le service cible fonctionne, puis ouvrez
`http://localhost:9090/targets`. Depuis un conteneur, les noms cibles sont
`api-gateway`, `product-service`, `supplier-service` et `purchase-service`.
L'endpoint attendu est `/actuator/prometheus`.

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

## Limites fonctionnelles

- Les paiements ne peuvent pas etre crees ou modifies via l'API : la facture
  associee est obligatoire mais ignoree en JSON. L'interface permet de les
  consulter et de les supprimer.
- Une facture peut etre creee et annulee (archivee), mais n'a pas d'endpoint de
  modification ou de suppression.
- L'endpoint `GET /facture/retrieve-facture/{id}` peut repondre `200` avec un
  corps vide lorsqu'aucune facture ne porte cet identifiant.
- La categorie d'un produit ne peut pas etre definie par l'API actuelle ; son
  champ de categorie est ignore en JSON. L'association a un stock est disponible.
- La creation d'un fournisseur exige `detailFournisseur.adresse` et
  `detailFournisseur.matricule`. A la mise a jour, omettre `detailFournisseur`
  conserve les details existants.
- Le mot de passe d'un operateur est requis a la creation comme a la mise a
  jour, mais n'est jamais retourne.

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
