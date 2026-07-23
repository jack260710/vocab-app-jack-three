import React from 'react';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { HomeScreen } from '@/screens/HomeScreen';
import { LearningScreen } from '@/screens/LearningScreen';
import { ReviewScreen } from '@/screens/ReviewScreen';
import { ProfileScreen } from '@/screens/ProfileScreen';

export type RootStackParamList = {
  Home: undefined;
  Learning: undefined;
  Review: undefined;
  Profile: undefined;
};

const Stack = createNativeStackNavigator<RootStackParamList>();

export function RootStack() {
  return (
    <Stack.Navigator initialRouteName="Home">
      <Stack.Screen name="Home" component={HomeScreen} options={{ title: '首页' }} />
      <Stack.Screen name="Learning" component={LearningScreen} options={{ title: '学习' }} />
      <Stack.Screen name="Review" component={ReviewScreen} options={{ title: '复习' }} />
      <Stack.Screen name="Profile" component={ProfileScreen} options={{ title: '我的' }} />
    </Stack.Navigator>
  );
}
