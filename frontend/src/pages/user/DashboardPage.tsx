import { useQuery } from "@tanstack/react-query";
import { Alert, Card, CardContent, CircularProgress, Stack, Typography } from "@mui/material";
import { getMyAccount } from "../../shared/api/bankingApi";

export function DashboardPage() {
  const { data, isLoading, isError } = useQuery({ queryKey: ["account"], queryFn: getMyAccount });

  if (isLoading) {
    return <CircularProgress />;
  }

  if (isError || !data) {
    return <Alert severity="error">Could not load account details.</Alert>;
  }

  return (
    <Stack direction={{ xs: "column", md: "row" }} spacing={2}>
      <Card sx={{ flex: 1 }}>
        <CardContent>
          <Typography variant="subtitle1">Available Balance</Typography>
          <Typography variant="h4">
            {data.currency} {data.availableBalance}
          </Typography>
        </CardContent>
      </Card>
      <Card sx={{ flex: 1 }}>
        <CardContent>
          <Typography variant="subtitle1">Held Balance</Typography>
          <Typography variant="h4">
            {data.currency} {data.heldBalance}
          </Typography>
        </CardContent>
      </Card>
    </Stack>
  );
}

