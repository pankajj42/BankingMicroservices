import { useQuery } from "@tanstack/react-query";
import {
  Alert,
  Chip,
  CircularProgress,
  MenuItem,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { useState } from "react";
import { listTransactions } from "../../shared/api/bankingApi";
import type { TransactionStatus, TransactionType } from "../../shared/types";

const typeOptions: TransactionType[] = ["DEPOSIT", "WITHDRAW", "TRANSFER_INTERNAL", "TRANSFER_EXTERNAL_OUT", "TRANSFER_EXTERNAL_IN"];
const statusOptions: TransactionStatus[] = ["PENDING", "PROCESSING", "PROCESSING_EXTERNAL", "COMPLETED", "FAILED", "EXPIRED"];

export function TransactionsPage() {
  const [type, setType] = useState<TransactionType | "">("");
  const [status, setStatus] = useState<TransactionStatus | "">("");

  const { data, isLoading, isError } = useQuery({
    queryKey: ["transactions", type, status],
    queryFn: () =>
      listTransactions({
        page: 0,
        size: 20,
        type: type || undefined,
        status: status || undefined,
      }),
  });

  return (
    <Paper sx={{ p: 3 }}>
      <Typography variant="h5" mb={2}>
        Transactions
      </Typography>
      <Stack direction="row" spacing={2} mb={2}>
        <TextField select label="Type" value={type} onChange={(e) => setType(e.target.value as TransactionType | "")}> 
          <MenuItem value="">All</MenuItem>
          {typeOptions.map((item) => (
            <MenuItem key={item} value={item}>
              {item}
            </MenuItem>
          ))}
        </TextField>
        <TextField select label="Status" value={status} onChange={(e) => setStatus(e.target.value as TransactionStatus | "")}> 
          <MenuItem value="">All</MenuItem>
          {statusOptions.map((item) => (
            <MenuItem key={item} value={item}>
              {item}
            </MenuItem>
          ))}
        </TextField>
      </Stack>

      {isLoading && <CircularProgress />}
      {isError && <Alert severity="error">Could not load transactions.</Alert>}
      {data && (
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>ID</TableCell>
              <TableCell>Type</TableCell>
              <TableCell>Status</TableCell>
              <TableCell>Amount</TableCell>
              <TableCell>Created</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {data.content.map((tx) => (
              <TableRow key={tx.id}>
                <TableCell>{tx.id.slice(0, 8)}</TableCell>
                <TableCell>{tx.type}</TableCell>
                <TableCell>
                  <Chip size="small" label={tx.status} color={tx.status === "COMPLETED" ? "success" : tx.status === "FAILED" ? "error" : "default"} />
                </TableCell>
                <TableCell>
                  {tx.currency} {tx.amount}
                </TableCell>
                <TableCell>{new Date(tx.createdAt).toLocaleString()}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
    </Paper>
  );
}

