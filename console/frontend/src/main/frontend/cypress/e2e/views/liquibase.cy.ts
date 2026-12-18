describe('Liquibase', () => {
  beforeEach(() => {
    cy.visit('/#/liquibase');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('Liquibase').assertCompliance();
  });
});
