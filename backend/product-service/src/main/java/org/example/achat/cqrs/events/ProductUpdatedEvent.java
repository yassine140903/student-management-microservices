package org.example.achat.cqrs.events;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProductUpdatedEvent {

	private String productId;
	private String codeProduit;
	private String libelleProduit;
	private float prix;
}
