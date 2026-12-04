package org.example.achat.produit.repositories;


import org.example.achat.produit.entities.Produit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProduitRepository extends JpaRepository<Produit, Long> {

	@Override
	@EntityGraph(attributePaths = {"stock", "categorieProduit"})
	List<Produit> findAll();

	@Override
	@EntityGraph(attributePaths = {"stock", "categorieProduit"})
	Optional<Produit> findById(Long id);
}
