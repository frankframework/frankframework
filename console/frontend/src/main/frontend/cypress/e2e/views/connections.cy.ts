describe('Connections', () => {
  beforeEach(() => {
    cy.visit('/#/connections');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('Connections').assertCompliance();
  });
});
