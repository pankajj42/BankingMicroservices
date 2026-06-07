import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from "@mui/material";
import { approveTransfer, declineTransfer, listPendingTransfers } from "../../shared/api/mockBankApi";
import type { TransferSessionResponse } from "../../shared/types";

function formatAge(iso: string) {
  const seconds = Math.floor((Date.now() - new Date(iso).getTime()) / 1000);
  if (seconds < 60) return `${seconds}s ago`;
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return `${minutes}m ago`;
  return `${Math.floor(minutes / 60)}h ago`;
}

export function MockTransferInitiatePage() {
  const queryClient = useQueryClient();

  const { data: sessions = [], isLoading, isError, refetch } = useQuery<TransferSessionResponse[]>({
    queryKey: ["mock-pending-transfers"],
    queryFn: listPendingTransfers,
    refetchInterval: 5000,
  });

  const approveMutation = useMutation({
    mutationFn: (id: string) => approveTransfer(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["mock-pending-transfers"] }),
  });

  const declineMutation = useMutation({
    mutationFn: (id: string) => declineTransfer(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["mock-pending-transfers"] }),
  });

  const busy = (id: string) =>
    (approveMutation.isPending && approveMutation.variables === id) ||
    (declineMutation.isPending && declineMutation.variables === id);

  return (
    <Paper sx={{ p: 3 }}>
      <Stack direction="row" justifyContent="space-between" alignItems="center" mb={2}>
        <Box>
          <Typography variant="h5">Pending External Transfer Requests</Typography>
          <Typography variant="body2" color="text.secondary">
            These transfers were initiated by customers of the destination bank and are waiting for
            mock-bank approval. Approve or decline each request — your decision fires the webhook
            back to the destination bank.
          </Typography>
        </Box>
        <Button variant="outlined" size="small" onClick={() => refetch()}>
          Refresh
        </Button>
      </Stack>

      {isLoading && <CircularProgress size={24} />}
      {isError && <Alert severity="error">Failed to load pending transfers.</Alert>}

      {!isLoading && sessions.length === 0 && (
        <Alert severity="info">No pending transfer requests at the moment.</Alert>
      )}

      {sessions.length > 0 && (
        <TableContainer>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Reference ID</TableCell>
                <TableCell>From</TableCell>
                <TableCell>To</TableCell>
                <TableCell align="right">Amount</TableCell>
                <TableCell>Received</TableCell>
                <TableCell align="center">Actions</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {sessions.map((s) => (
                <TableRow key={s.id}>
                  <TableCell>
                    <Typography variant="caption" fontFamily="monospace">
                      {s.id.slice(0, 8)}…
                    </Typography>
                  </TableCell>
                  <TableCell>{s.fromAccountRef}</TableCell>
                  <TableCell>{s.toAccountRef}</TableCell>
                  <TableCell align="right">
                    <Chip
                      label={`${s.currency} ${Number(s.amount).toLocaleString("en-IN", { minimumFractionDigits: 2 })}`}
                      size="small"
                      color="default"
                    />
                  </TableCell>
                  <TableCell>{formatAge(s.createdAt)}</TableCell>
                  <TableCell align="center">
                    <Stack direction="row" spacing={1} justifyContent="center">
                      <Button
                        size="small"
                        variant="contained"
                        color="success"
                        disabled={busy(s.id)}
                        onClick={() => approveMutation.mutate(s.id)}
                      >
                        Approve
                      </Button>
                      <Button
                        size="small"
                        variant="contained"
                        color="error"
                        disabled={busy(s.id)}
                        onClick={() => declineMutation.mutate(s.id)}
                      >
                        Decline
                      </Button>
                    </Stack>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
      )}

      {(approveMutation.isError || declineMutation.isError) && (
        <Alert sx={{ mt: 2 }} severity="error">
          Action failed. Please try again.
        </Alert>
      )}
    </Paper>
  );
}



