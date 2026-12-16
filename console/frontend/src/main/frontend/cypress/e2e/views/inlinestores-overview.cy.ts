describe('Inlinestores Overview', () => {
  beforeEach(() => {
    cy.visit('/#/inlinestores/overview');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('Inlinestores Overview').assertCompliance();
  });
});
