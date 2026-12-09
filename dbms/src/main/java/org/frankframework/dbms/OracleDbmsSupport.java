/*
   Copyright 2013, 2015, 2018, 2019 Nationale-Nederlanden, 2020-2023 WeAreFrank!

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
*/
package org.frankframework.dbms;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLType;
import java.util.List;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;

/**
 * @author Gerrit van Brakel
 */
public class OracleDbmsSupport extends GenericDbmsSupport {

	private static final SQLType ORACLE_CURSOR_TYPE_DEF = new CustomSQLType("Oracle", -10 /* (OracleTypes.CURSOR) */);

	@Override
	public Dbms getDbms() {
		return Dbms.ORACLE;
	}

	@Override
	public boolean hasSkipLockedFunctionality() {
		return true;
	}

	@Override
	public String getSysDate() {
		return "SYSDATE";
	}

	@Override
	public String getFromForTablelessSelect() {
		return "FROM DUAL";
	}

	@Override
	public String getAutoIncrementKeyFieldType() {
		return "NUMBER(10)";
	}

	@Override
	public boolean autoIncrementKeyMustBeInserted() {
		return true;
	}

	@Override
	public String autoIncrementInsertValue(String sequenceName) {
		return sequenceName + ".NEXTVAL";
	}

	@Override
	public boolean autoIncrementUsesSequenceObject() {
		return true;
	}

	@Override
	public @NonNull String getTextFieldType() {
		return "VARCHAR2";
	}


	@Override
	public String prepareQueryTextForWorkQueueReading(int batchSize, String selectQuery, int wait) throws DbmsException {
		if (StringUtils.isEmpty(selectQuery) || !selectQuery.toLowerCase().startsWith(KEYWORD_SELECT)) {
			throw new DbmsException("query [" + selectQuery + "] must start with keyword [" + KEYWORD_SELECT + "]");
		}
		/*
		 * see:
		 * http://www.psoug.org/reference/deadlocks.html
		 * http://www.psoug.org/reference/select.html
		 * http://www.ss64.com/ora/select.html
		 * http://forums.oracle.com/forums/thread.jspa?threadID=664986
		 */
		if (wait < 0) {
			return selectQuery + " FOR UPDATE SKIP LOCKED";
		} else {
			return selectQuery + " FOR UPDATE WAIT " + wait;
		}
	}

	@Override
	public String prepareQueryTextForWorkQueuePeeking(int batchSize, String selectQuery, int wait) {
		if (wait <= 0) {
			return selectQuery + " FOR UPDATE SKIP LOCKED";
		} else {
			return selectQuery + " FOR UPDATE WAIT " + wait;
		}
	}

	@Override
	public String provideIndexHintAfterFirstKeyword(String tableName, String indexName) {
		return " /*+ INDEX ( " + tableName + " " + indexName + " ) */ ";
	}

	@Override
	public String provideFirstRowsHintAfterFirstKeyword(int rowCount) {
		return " /*+ FIRST_ROWS( " + rowCount + " ) */ ";
	}

	@Override
	public void updateClob(@NonNull ResultSet rs, int column, @NonNull Object clobUpdateHandle) {
		// updateClob is not required for Oracle
		// rs.updateClob(column, (Clob)clobUpdateHandle);
	}

	@Override
	public void updateClob(@NonNull ResultSet rs, String column, @NonNull Object clobUpdateHandle) {
		// updateClob is not required for Oracle
		// rs.updateClob(column, (Clob)clobUpdateHandle);
	}

	@Override
	public void updateBlob(@NonNull ResultSet rs, int column, @NonNull Object blobUpdateHandle) {
		// updateBlob is not required for Oracle
		// rs.updateBlob(column, (Blob)blobUpdateHandle);
	}

	@Override
	public void updateBlob(@NonNull ResultSet rs, @NonNull String column, @NonNull Object blobUpdateHandle) {
		// updateBlob is not required for Oracle
		// rs.updateBlob(column, (Blob)blobUpdateHandle);
	}

	@Override
	public String getSchema(Connection conn) throws DbmsException {
		return DbmsUtil.executeStringQuery(conn, "SELECT SYS_CONTEXT('USERENV','CURRENT_SCHEMA') FROM DUAL");
	}

	@NonNull
	@Override
	public String getBooleanValue(boolean value) {
		return value ? "1" : "0";
	}

	@Override
	public ResultSet getTableColumns(Connection conn, String schemaName, String tableName, String columnNamePattern) throws DbmsException {
		return super.getTableColumns(conn, schemaName, tableName.toUpperCase(), columnNamePattern != null ? columnNamePattern.toUpperCase() : null);
	}

	@Override
	public boolean isTablePresent(Connection conn, String schemaName, String tableName) throws DbmsException {
		return super.isTablePresent(conn, schemaName, tableName.toUpperCase());
	}

	@Override
	public boolean isColumnPresent(Connection conn, String schemaName, String tableName, String columnName) throws DbmsException {
		return super.isColumnPresent(conn, schemaName, tableName.toUpperCase(), columnName.toUpperCase());
	}

	@Override
	public boolean isSequencePresent(Connection conn, String schemaOwner, String tableName, String sequenceName) {
		String query = "select count(*) from all_sequences where sequence_owner='" + schemaOwner.toUpperCase() + "' and sequence_name='" + sequenceName.toUpperCase() + "'";
		try {
			return DbmsUtil.executeIntQuery(conn, query) >= 1;
		} catch (Exception e) {
			log.warn("could not determine presence of sequence [{}]", sequenceName, e);
			return false;
		}
	}

	@Override
	public boolean hasIndexOnColumn(Connection conn, String schemaOwner, String tableName, String columnName) throws DbmsException {
		return super.hasIndexOnColumn(conn, schemaOwner.toUpperCase(), tableName.toUpperCase(), columnName.toUpperCase());
	}

	@Override
	public boolean hasIndexOnColumns(Connection conn, String schemaOwner, String tableName, List<String> columns) {
		List<String> columnsUC = columns.stream().map(c -> c.toUpperCase()).collect(Collectors.toList());
		return doHasIndexOnColumns(conn, schemaOwner.toUpperCase(), tableName.toUpperCase(), columnsUC,
				"all_indexes", "all_ind_columns",
				"TABLE_OWNER", "TABLE_NAME", "INDEX_NAME", "column_name", "column_position");
	}

	@Override
	public boolean isStoredProcedureResultSetSupported() {
		return false;
	}

	@Override
	public boolean canFetchStatementParameterMetaData() {
		return false;
	}

	@NonNull
	@Override
	public SQLType getCursorSqlType() {
		return ORACLE_CURSOR_TYPE_DEF;
	}
}
