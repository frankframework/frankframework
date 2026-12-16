describe('Webservices', () => {
  beforeEach(() => {
    cy.visit('/#/webservices');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('Webservices').assertCompliance();
  });
});
