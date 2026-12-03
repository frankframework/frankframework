describe('Test a ServiceListener', () => {
  beforeEach(() => {
    cy.visit('/#/test-service-listener');
    cy.get('[data-cy=test-service-listener__service__input] input').should('not.be.disabled');
    cy.get('[data-cy=test-service-listener__service__input]').type('ManageDatabase-ws{enter}');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('Test a ServiceListener').assertCompliance();
  });
});
