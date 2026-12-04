package org.example.achat.facture.controllers;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import org.example.achat.facture.dto.CreateFactureRequest;
import org.example.achat.facture.entities.DetailFacture;
import org.example.achat.facture.entities.Facture;
import org.example.achat.facture.services.IFactureService;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


@RestController
@Tag(name = "Factures", description = "Invoice management")
@RequestMapping("/facture")
@CrossOrigin("*")
public class FactureRestController {

    @Autowired
    IFactureService factureService;

    // http://localhost:8089/SpringMVC/facture/retrieve-all-factures
    @GetMapping("/retrieve-all-factures")
    @ResponseBody
    public List<Facture> getFactures() {
        List<Facture> list = factureService.retrieveAllFactures();
        return list;
    }

    // http://localhost:8089/SpringMVC/facture/retrieve-facture/8
    @GetMapping("/retrieve-facture/{facture-id}")
    @ResponseBody
    public Facture retrieveFacture(@PathVariable("facture-id") Long factureId) {
        return factureService.retrieveFacture(factureId);
    }

    // http://localhost:8089/SpringMVC/facture/add-facture/{fournisseur-id}
    @PostMapping("/add-facture")
    @ResponseBody
    public Facture addFacture(@Valid @RequestBody CreateFactureRequest request) {
        Facture factureRequest = new Facture();
        factureRequest.setDateCreationFacture(request.dateCreationFacture());
        factureRequest.setArchivee(request.archivee());
        factureRequest.setFournisseurId(request.fournisseurId());

        Set<DetailFacture> details = new HashSet<>();
        for (CreateFactureRequest.DetailRequest requestedDetail : request.detailsFacture()) {
            DetailFacture detail = new DetailFacture();
            detail.setQteCommandee(requestedDetail.qteCommandee());
            detail.setPourcentageRemise(requestedDetail.pourcentageRemise());
            detail.setProduitId(requestedDetail.produit().idProduit());
            detail.setFacture(factureRequest);
            details.add(detail);
        }
        factureRequest.setDetailsFacture(details);

        Facture facture = factureService.addFacture(factureRequest);
        return facture;
    }

    /*
     * une facture peut etre annulé si elle a été saisie par erreur Pour ce
     * faire, il suffit de mettre le champs active à false
     */
    // http://localhost:8089/SpringMVC/facture/cancel-facture/{facture-id}
    @PutMapping("/cancel-facture/{facture-id}")
    @ResponseBody
    public void cancelFacture(@PathVariable("facture-id") Long factureId) {
        factureService.cancelFacture(factureId);
    }

    // http://localhost:8089/SpringMVC/facture/getFactureByFournisseur/{fournisseur-id}
    @GetMapping("/getFactureByFournisseur/{fournisseur-id}")
    @ResponseBody
    public List<Facture> getFactureByFournisseur(@PathVariable("fournisseur-id") Long fournisseurId) {
        return factureService.getFacturesByFournisseur(fournisseurId);
    }

    // http://localhost:8089/SpringMVC/facture/assignOperateurToFacture/1/1
    @PutMapping(value = "/assignOperateurToFacture/{idOperateur}/{idFacture}")
    public void assignOperateurToFacture(@PathVariable("idOperateur") Long idOperateur, @PathVariable("idFacture") Long idFacture) {
        factureService.assignOperateurToFacture(idOperateur, idFacture);
    }

    // http://localhost:8089/SpringMVC/facture/pourcentageRecouvrement/{startDate}/{endDate}
    @GetMapping(value = "/pourcentageRecouvrement/{startDate}/{endDate}")
    public float pourcentageRecouvrement(
            @PathVariable(name = "startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date startDate,
            @PathVariable(name = "endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date endDate) {
        return factureService.pourcentageRecouvrement(startDate, endDate);
    }

}
