describe('JDBC Browse Tables', () => {
  beforeEach(() => {
    cy.visit('/#/jdbc/browse-tables');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('JDBC Browse Tables').assertCompliance();
  });
});
