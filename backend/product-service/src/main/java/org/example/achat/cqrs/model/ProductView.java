package org.example.achat.cqrs.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cqrs_product_view")
public class ProductView {

	@Id
	private String productId;
	private String codeProduit;
	private String libelleProduit;
	private float prix;

	protected ProductView() {
	}

	public ProductView(String productId, String codeProduit, String libelleProduit, float prix) {
		this.productId = productId;
		this.codeProduit = codeProduit;
		this.libelleProduit = libelleProduit;
		this.prix = prix;
	}

	public String getProductId() {
		return productId;
	}

	public String getCodeProduit() {
		return codeProduit;
	}

	public String getLibelleProduit() {
		return libelleProduit;
	}

	public float getPrix() {
		return prix;
	}

	public void update(String codeProduit, String libelleProduit, float prix) {
		this.codeProduit = codeProduit;
		this.libelleProduit = libelleProduit;
		this.prix = prix;
	}
}
