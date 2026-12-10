describe('Ibisstore Summary', () => {
  beforeEach(() => {
    cy.visit('/#/ibisstore-summary');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('Ibisstore Summary').assertCompliance();
  });
});
