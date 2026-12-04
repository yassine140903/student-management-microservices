package org.example.achat.cqrs.commands;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.axonframework.modelling.command.TargetAggregateIdentifier;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProductCommand {

	@TargetAggregateIdentifier
	private String productId;
	private String codeProduit;
	private String libelleProduit;
	private float prix;
}
